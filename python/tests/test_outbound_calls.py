"""Starting a call from your own code, against spec/fixtures/outbound-calls.json.

What is sent, what each answer becomes, and how the application's token is fetched and kept.
"""

from __future__ import annotations

import asyncio
import json
import urllib.parse
from collections.abc import Mapping
from dataclasses import dataclass, field
from typing import Any

import pytest

from veloquix_botrunner import BotRunnerError, OutboundCallError, OutboundCalls, StartedCall

from . import fixtures

ENDPOINT = "https://calls.example"
AUTHORITY = "https://auth.example"
SPEC = fixtures.read_json("outbound-calls.json")


@dataclass
class Veloquix:
    """Stands in for Veloquix: issues numbered tokens and answers the call route with what the test set."""

    status: int = 202
    body: str = SPEC["answers"][0]["body"]
    token_status: int = 200
    token_body: str | None = None
    refuse_first_token: bool = False
    unreachable: bool = False
    calls: list[dict[str, Any]] = field(default_factory=list)
    token_requests: list[dict[str, Any]] = field(default_factory=list)

    def __call__(
        self, method: str, url: str, headers: Mapping[str, str], body: bytes, timeout: float
    ) -> tuple[int, str]:
        assert method == "POST"
        if self.unreachable:
            raise OSError("connection refused")
        if url.startswith(AUTHORITY):
            self.token_requests.append({"url": url, "headers": dict(headers), "body": body.decode()})
            granted = {"access_token": f"token-{len(self.token_requests)}", "expires_in": 3600}
            return self.token_status, self.token_body or json.dumps(granted)

        self.calls.append({"url": url, "authorization": headers.get("Authorization"), "body": body.decode()})
        if self.refuse_first_token and len(self.calls) == 1:
            return 401, ""
        return self.status, self.body


def calls_for(veloquix: Veloquix) -> OutboundCalls:
    return OutboundCalls(
        account_id=SPEC["accountId"],
        application_id=SPEC["applicationId"],
        client_id=SPEC["clientId"],
        client_secret=SPEC["clientSecret"],
        endpoint=ENDPOINT,
        authority=AUTHORITY,
        transport=veloquix,
    )


def start(calls: OutboundCalls, spec: dict[str, Any]) -> StartedCall:
    options: dict[str, Any] = {}
    if "timeoutSeconds" in spec:
        options["timeout_seconds"] = spec["timeoutSeconds"]
    if "detectAnsweringMachine" in spec:
        options["detect_answering_machine"] = spec["detectAnsweringMachine"]
    if "actionName" in spec:
        options["action_name"] = spec["actionName"]
    return calls.start(spec["to"], spec["from"], **options)


@pytest.mark.parametrize("spec", SPEC["calls"], ids=lambda spec: spec["name"])
def test_each_call_is_sent_as_the_fixture_says(spec: dict[str, Any]) -> None:
    veloquix = Veloquix()
    start(calls_for(veloquix), spec)

    (sent,) = veloquix.calls
    assert sent["url"] == ENDPOINT + SPEC["path"]
    assert sent["authorization"] == "Bearer token-1"
    assert json.loads(sent["body"]) == spec["body"]


@pytest.mark.parametrize("answer", SPEC["answers"], ids=lambda answer: answer["name"])
def test_each_answer_becomes_what_the_fixture_says(answer: dict[str, Any]) -> None:
    calls = calls_for(Veloquix(status=answer["status"], body=answer["body"]))

    if "errorStatus" not in answer:
        started = start(calls, SPEC["calls"][0])
        assert started.conversation_id == answer["conversationId"]
        assert started.connection_id == answer["connectionId"]
        return

    with pytest.raises(OutboundCallError) as refused:
        start(calls, SPEC["calls"][0])
    assert refused.value.status == answer["errorStatus"]
    assert answer["errorContains"] in str(refused.value)


def test_the_token_is_asked_for_once_as_the_fixture_says_and_kept() -> None:
    veloquix = Veloquix()
    calls = calls_for(veloquix)
    start(calls, SPEC["calls"][0])
    start(calls, SPEC["calls"][0])

    (asked,) = veloquix.token_requests
    assert asked["url"] == AUTHORITY + SPEC["tokenPath"]
    assert asked["headers"]["Content-Type"] == "application/x-www-form-urlencoded"
    assert dict(urllib.parse.parse_qsl(asked["body"], strict_parsing=True)) == SPEC["tokenForm"]
    assert len(veloquix.calls) == 2


def test_a_refused_token_is_replaced_once_then_the_call_goes_through() -> None:
    veloquix = Veloquix(refuse_first_token=True)
    started = start(calls_for(veloquix), SPEC["calls"][0])

    assert started.conversation_id
    assert len(veloquix.token_requests) == 2
    assert [call["authorization"] for call in veloquix.calls] == ["Bearer token-1", "Bearer token-2"]


def test_a_token_that_is_never_accepted_is_an_error_not_a_loop() -> None:
    veloquix = Veloquix(status=401, body="")
    with pytest.raises(OutboundCallError) as refused:
        start(calls_for(veloquix), SPEC["calls"][0])

    assert refused.value.status == 401
    assert len(veloquix.calls) == 2


def test_no_token_issued_says_why() -> None:
    veloquix = Veloquix(
        token_status=400, token_body='{"error":"invalid_client","error_description":"Unknown client."}'
    )
    with pytest.raises(OutboundCallError) as refused:
        start(calls_for(veloquix), SPEC["calls"][0])

    assert "Unknown client." in str(refused.value)
    assert refused.value.status == 400
    assert veloquix.calls == []


def test_what_is_missing_is_said_before_anything_is_sent() -> None:
    with pytest.raises(OutboundCallError):
        OutboundCalls(client_id="a", client_secret="b")
    with pytest.raises(OutboundCallError):
        OutboundCalls(account_id="7", application_id="x")


@pytest.mark.parametrize(("to", "from_number"), [("+12145550100", ""), ("", "+12145550199"), (" ", " ")])
def test_a_call_without_both_numbers_is_never_sent(to: str, from_number: str) -> None:
    veloquix = Veloquix()
    with pytest.raises(OutboundCallError):
        calls_for(veloquix).start(to, from_number)

    assert veloquix.calls == []
    assert veloquix.token_requests == []


def test_an_unreachable_veloquix_is_an_error_without_a_status() -> None:
    with pytest.raises(OutboundCallError) as failed:
        start(calls_for(Veloquix(unreachable=True)), SPEC["calls"][0])

    assert failed.value.status is None
    assert AUTHORITY in str(failed.value)
    assert isinstance(failed.value, BotRunnerError)


def test_a_token_provider_replaces_the_client_id_and_secret() -> None:
    veloquix = Veloquix()
    calls = OutboundCalls(
        account_id=int(SPEC["accountId"]),
        application_id=SPEC["applicationId"],
        token_provider=lambda: "my-own-token",
        endpoint=ENDPOINT + "/",
        transport=veloquix,
    )
    start(calls, SPEC["calls"][0])

    assert veloquix.token_requests == []
    assert [call["url"] for call in veloquix.calls] == [ENDPOINT + SPEC["path"]]
    assert [call["authorization"] for call in veloquix.calls] == ["Bearer my-own-token"]


def test_a_call_can_be_started_from_async_code() -> None:
    veloquix = Veloquix()
    spec = SPEC["calls"][1]
    started = asyncio.run(
        calls_for(veloquix).astart(
            spec["to"],
            spec["from"],
            timeout_seconds=spec["timeoutSeconds"],
            detect_answering_machine=spec["detectAnsweringMachine"],
            action_name=spec["actionName"],
        )
    )

    assert started.conversation_id == SPEC["answers"][0]["conversationId"]
    assert json.loads(veloquix.calls[0]["body"]) == spec["body"]
