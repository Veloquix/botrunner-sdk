from __future__ import annotations

import asyncio
import base64
import hashlib
import hmac
import io
import json
import logging
import time
from collections.abc import Callable
from typing import Any

import jwt
import pytest
from cryptography.hazmat.primitives import serialization
from cryptography.hazmat.primitives.asymmetric import rsa

from veloquix_botrunner import BotRunner, BotRunnerError, Conversation, WebhookResult

from . import fixtures

ISSUER = "https://auth.veloquix.com/"
KEY_ID = "test-key"
SIGNING_KEY = rsa.generate_private_key(public_exponent=65537, key_size=2048)
OTHER_KEY = rsa.generate_private_key(public_exponent=65537, key_size=2048)


def jwks(key: rsa.RSAPrivateKey = SIGNING_KEY, key_id: str = KEY_ID) -> str:
    entry = jwt.algorithms.RSAAlgorithm.to_jwk(key.public_key(), as_dict=True)
    return json.dumps({"keys": [{**entry, "kid": key_id, "use": "sig", "alg": "RS256"}]})


class Webhook:
    """A bot whose keys come from the test instead of the network."""

    def __init__(self, **options: Any) -> None:
        self.bot = BotRunner(**{"account_id": "1001", "application_id": "App-1", **options})
        self.keys = jwks()
        self.key_fetches = 0
        self.bot._tokens._fetch_keys = self._fetch

    def _fetch(self, url: str) -> str:
        self.key_fetches += 1
        assert url == "https://auth.veloquix.com/.well-known/jwks"
        return self.keys

    def handle(self, authorization: str | None, body: bytes | str | None = None) -> WebhookResult:
        return self.bot.handle(authorization, BODY if body is None else body, greet)


def greet(conversation: Conversation) -> None:
    conversation.say("greeting", "Hello!")


def token(
    account_id: object = "1001",
    application_id: object = "app-1",
    *,
    issuer: str = ISSUER,
    expires_in: float = 300,
    not_before_in: float | None = None,
    key: rsa.RSAPrivateKey = SIGNING_KEY,
    key_id: str | None = KEY_ID,
) -> str:
    now = time.time()
    claims = {
        "iss": issuer,
        "AccountId": account_id,
        "ApplicationId": application_id,
        "nbf": int(now + (expires_in - 600 if not_before_in is None else not_before_in)),
        "exp": int(now + expires_in),
    }
    headers = {"kid": key_id} if key_id is not None else None
    return "Bearer " + jwt.encode(claims, key, algorithm="RS256", headers=headers)


def unsigned_part(data: dict[str, object]) -> str:
    return base64.urlsafe_b64encode(json.dumps(data).encode()).rstrip(b"=").decode()


BODY = fixtures.read("requests/call-received.json")


def test_valid_call_runs_the_bot_and_replies() -> None:
    result = Webhook().handle(token())

    assert result.status_code == 200
    assert result.body is not None
    response = json.loads(result.body)
    assert response["actions"][0]["type"] == "Talk"
    assert response["actions"][0]["message"] == "Hello!"
    assert response["conversationId"] == "00000000-0000-0000-0000-000000000001"
    assert WebhookResult.content_type == "application/json"


def test_handler_sees_who_the_call_is_for() -> None:
    seen: list[Conversation] = []

    webhook = Webhook()
    webhook.bot.handle(token(), BODY.encode("utf-8"), seen.append)

    assert seen[0].account_id == "1001"
    assert seen[0].application_id == "app-1"


def test_keys_are_fetched_once_and_reused() -> None:
    webhook = Webhook()

    webhook.handle(token())
    webhook.handle(token())

    assert webhook.key_fetches == 1


@pytest.mark.parametrize("header", [None, "", "Basic abc", "Bearer not-a-token", "Bearer a b"])
def test_missing_or_malformed_token_is_refused(header: str | None) -> None:
    result = Webhook().handle(header)

    assert result.status_code == 401
    assert result.body is None


def test_wrong_account_or_application_is_refused() -> None:
    assert Webhook().handle(token(account_id="2002")).status_code == 401
    assert Webhook().handle(token(application_id="app-2")).status_code == 401


def test_ids_may_be_numbers_and_are_compared_as_text() -> None:
    assert Webhook().handle(token(account_id=1001)).status_code == 200
    assert Webhook(account_id=1001).handle(token(account_id=1001)).status_code == 200
    assert Webhook().handle(token(application_id="APP-1")).status_code == 200
    assert Webhook().handle(token(account_id=None)).status_code == 401
    assert Webhook().handle(token(account_id=True)).status_code == 401


def test_wrong_issuer_expired_or_forged_is_refused() -> None:
    assert Webhook().handle(token(issuer="https://auth.example.test/")).status_code == 401
    assert Webhook().handle(token(expires_in=-3600)).status_code == 401
    assert Webhook().handle(token(key=OTHER_KEY)).status_code == 401
    assert Webhook().handle(token(not_before_in=3600, expires_in=7200)).status_code == 401


def test_five_minutes_of_clock_skew_are_allowed() -> None:
    assert Webhook().handle(token(expires_in=-120)).status_code == 200
    assert Webhook().handle(token(not_before_in=120, expires_in=600)).status_code == 200
    assert Webhook().handle(token(expires_in=-600)).status_code == 401


def test_a_token_without_an_expiry_is_refused() -> None:
    claims = {"iss": ISSUER, "AccountId": "1001", "ApplicationId": "app-1"}
    forever = jwt.encode(claims, SIGNING_KEY, algorithm="RS256", headers={"kid": KEY_ID})

    assert Webhook().handle(f"Bearer {forever}").status_code == 401


def test_only_rs256_is_accepted() -> None:
    claims = {"iss": ISSUER, "AccountId": "1001", "ApplicationId": "app-1", "exp": int(time.time()) + 300}
    payload = unsigned_part(claims)

    unsigned = f"{unsigned_part({'alg': 'none', 'typ': 'JWT', 'kid': KEY_ID})}.{payload}."
    assert Webhook().handle(f"Bearer {unsigned}").status_code == 401

    # Signed with the published public key as if it were a shared secret.
    public_pem = SIGNING_KEY.public_key().public_bytes(
        serialization.Encoding.PEM, serialization.PublicFormat.SubjectPublicKeyInfo
    )
    signing_input = f"{unsigned_part({'alg': 'HS256', 'typ': 'JWT', 'kid': KEY_ID})}.{payload}"
    signature = hmac.new(public_pem, signing_input.encode(), hashlib.sha256).digest()
    confused = f"{signing_input}.{base64.urlsafe_b64encode(signature).rstrip(b'=').decode()}"
    assert Webhook().handle(f"Bearer {confused}").status_code == 401

    rs512 = jwt.encode(claims, SIGNING_KEY, algorithm="RS512", headers={"kid": KEY_ID})
    assert Webhook().handle(f"Bearer {rs512}").status_code == 401


def test_both_names_of_the_default_issuer_are_accepted() -> None:
    assert Webhook().handle(token(issuer="https://auth.live.veloquix.com")).status_code == 200
    assert Webhook().handle(token(issuer="https://auth.veloquix.com")).status_code == 200


def test_another_authority_only_trusts_itself() -> None:
    webhook = Webhook(authority="https://login.example.test")
    webhook.bot._tokens._fetch_keys = lambda url: (
        jwks() if url == "https://login.example.test/.well-known/jwks" else pytest.fail(url)
    )

    assert webhook.handle(token(issuer="https://login.example.test")).status_code == 200
    assert webhook.handle(token(issuer="https://login.example.test/")).status_code == 200
    assert webhook.handle(token()).status_code == 401


def test_authorize_replaces_the_fixed_ids() -> None:
    def authorize(account_id: str, application_id: str) -> bool:
        return account_id == "2002" and application_id == "app-9"

    webhook = Webhook(account_id=None, application_id=None, authorize=authorize)

    assert webhook.handle(token("2002", "app-9")).status_code == 200
    assert webhook.handle(token()).status_code == 401


def test_an_unknown_key_refetches_the_keys_but_not_too_often() -> None:
    webhook = Webhook()
    assert webhook.handle(token()).status_code == 200

    # The issuer rotates its key; the cached keys were fetched a moment ago, so they are kept.
    webhook.keys = jwks(OTHER_KEY, "next-key")
    rotated = token(key=OTHER_KEY, key_id="next-key")
    assert webhook.handle(rotated).status_code == 401
    assert webhook.key_fetches == 1

    # Once they are old enough the unknown key triggers one refetch.
    webhook.bot._tokens._keys_fetched -= 31
    assert webhook.handle(rotated).status_code == 200
    assert webhook.key_fetches == 2
    assert webhook.handle(rotated).status_code == 200
    assert webhook.key_fetches == 2

    webhook.bot._tokens._keys_fetched -= 31
    assert webhook.handle(token(key_id="never-published")).status_code == 401
    assert webhook.key_fetches == 3


def test_keys_that_cannot_be_fetched_refuse_the_call() -> None:
    webhook = Webhook()

    def fail(url: str) -> str:
        raise OSError("offline")

    webhook.bot._tokens._fetch_keys = fail
    assert webhook.handle(token()).status_code == 401

    webhook.bot._tokens._fetch_keys = webhook._fetch
    assert webhook.handle(token()).status_code == 200


def test_unreadable_body_is_a_bad_request() -> None:
    result = Webhook().handle(token(), "{ nope")

    assert result.status_code == 400
    assert result.body is None


def test_missing_configuration_fails_at_startup() -> None:
    with pytest.raises(BotRunnerError):
        BotRunner()
    with pytest.raises(BotRunnerError):
        BotRunner(account_id="1")
    with pytest.raises(BotRunnerError):
        BotRunner(account_id="1", application_id="2", authority="http://plain.example.test")


def test_refusals_are_logged_without_the_token(caplog: pytest.LogCaptureFixture) -> None:
    forged = token(key=OTHER_KEY)

    with caplog.at_level(logging.WARNING, logger="veloquix_botrunner"):
        Webhook().handle(forged)
        Webhook().handle(token(account_id="2002"))

    assert len(caplog.records) == 2
    assert all(record.levelno == logging.WARNING for record in caplog.records)
    assert "2002" in caplog.records[1].getMessage()
    assert forged.split()[1] not in caplog.text


def test_handler_errors_propagate() -> None:
    def broken(_: Conversation) -> None:
        raise RuntimeError("boom")

    with pytest.raises(RuntimeError, match="boom"):
        Webhook().bot.handle(token(), BODY, broken)


def test_async_handlers_run_on_the_async_path_only() -> None:
    async def greet_later(conversation: Conversation) -> None:
        await asyncio.sleep(0)
        conversation.say("greeting", "Hello, later!")

    webhook = Webhook()

    result = asyncio.run(webhook.bot.handle_async(token(), BODY, greet_later))
    assert result.body is not None
    assert json.loads(result.body)["actions"][0]["message"] == "Hello, later!"

    result = asyncio.run(webhook.bot.handle_async(token(), BODY, greet))
    assert result.status_code == 200
    assert asyncio.run(webhook.bot.handle_async(None, BODY, greet_later)).status_code == 401

    with pytest.raises(BotRunnerError, match="async"):
        webhook.bot.handle(token(), BODY, greet_later)


def call_asgi(
    app: Callable[..., Any], method: str, authorization: str | None, chunks: list[bytes]
) -> tuple[int, dict[bytes, bytes], bytes]:
    headers = [(b"Authorization", authorization.encode())] if authorization else []
    scope = {"type": "http", "method": method, "path": "/", "headers": headers}
    incoming = [
        {"type": "http.request", "body": chunk, "more_body": index < len(chunks) - 1}
        for index, chunk in enumerate(chunks)
    ]
    sent: list[dict[str, Any]] = []

    async def receive() -> dict[str, Any]:
        return incoming.pop(0)

    async def send(message: dict[str, Any]) -> None:
        sent.append(message)

    asyncio.run(app(scope, receive, send))
    start, *bodies = sent
    return start["status"], dict(start["headers"]), b"".join(message["body"] for message in bodies)


def test_asgi_application_answers_posts() -> None:
    async def greet_later(conversation: Conversation) -> None:
        conversation.say("greeting", "Hello!")

    app = Webhook().bot.asgi(greet_later)
    body = BODY.encode("utf-8")

    status, headers, content = call_asgi(app, "POST", token(), [body[:100], body[100:]])
    assert status == 200
    assert headers[b"content-type"] == b"application/json"
    assert json.loads(content)["actions"][0]["message"] == "Hello!"

    status, headers, content = call_asgi(app, "POST", None, [body])
    assert (status, content) == (401, b"")
    assert b"content-type" not in headers

    assert call_asgi(app, "POST", token(), [b"{ nope"])[0] == 400
    assert call_asgi(app, "GET", token(), [b""])[0] == 405


def call_wsgi(
    app: Callable[..., Any], method: str, authorization: str | None, body: bytes
) -> tuple[str, dict[str, str], bytes]:
    environ: dict[str, Any] = {
        "REQUEST_METHOD": method,
        "CONTENT_LENGTH": str(len(body)),
        "wsgi.input": io.BytesIO(body),
    }
    if authorization:
        environ["HTTP_AUTHORIZATION"] = authorization
    started: list[tuple[str, list[tuple[str, str]]]] = []

    content = b"".join(app(environ, lambda status, headers: started.append((status, headers))))
    return started[0][0], dict(started[0][1]), content


def test_wsgi_application_answers_posts() -> None:
    app = Webhook().bot.wsgi(greet)
    body = BODY.encode("utf-8")

    status, headers, content = call_wsgi(app, "POST", token(), body)
    assert status == "200 OK"
    assert headers["Content-Type"] == "application/json"
    assert json.loads(content)["actions"][0]["message"] == "Hello!"

    status, headers, content = call_wsgi(app, "POST", None, body)
    assert (status, content) == ("401 Unauthorized", b"")
    assert "Content-Type" not in headers

    assert call_wsgi(app, "POST", token(), b"{ nope")[0] == "400 Bad Request"
    assert call_wsgi(app, "GET", token(), b"")[0] == "405 Method Not Allowed"
