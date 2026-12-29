"""Starts a phone call from your own code when no conversation is open."""

from __future__ import annotations

import asyncio
import json
import threading
import time
import urllib.error
import urllib.parse
import urllib.request
from collections.abc import Callable, Mapping
from dataclasses import dataclass
from typing import Any

from .errors import BotRunnerError

DEFAULT_ENDPOINT = "https://omni-ingress.live.veloquix.com"
DEFAULT_AUTHORITY = "https://auth.veloquix.com"

Transport = Callable[[str, str, Mapping[str, str], bytes, float], tuple[int, str]]
"""Sends one request: ``(method, url, headers, body, timeout)`` to ``(status, text)``.

The default uses :mod:`urllib`. Pass your own to go through a proxy, a session, or a test double.
"""


@dataclass(frozen=True, slots=True, kw_only=True)
class StartedCall:
    """A dial that is under way.

    Nothing has been answered yet: your handler hears ``OutboundCallStarted`` or ``ConnectionMissed``
    next, under ``conversation_id``. ``connection_id`` is the connection the phone call belongs to once
    it is answered.
    """

    conversation_id: str
    connection_id: str | None = None


class OutboundCallError(BotRunnerError):
    """Veloquix did not start the call, or could not be reached. The message says which and why.

    ``status`` is the HTTP status Veloquix answered with, when it answered.
    """

    def __init__(self, message: str, status: int | None = None) -> None:
        super().__init__(message)
        self.status = status


class OutboundCalls:
    """Starts a phone call from your own code when no conversation is open.

    A reminder at nine, an alert when a job fails. (Inside a conversation, queue an ``OutboundDial``
    action instead.) The bot calls ``to`` from one of its own numbers, and everything that follows
    reaches your handler like any other conversation. Outbound calling must be enabled for the
    application. Make one and keep it: it is safe to share between threads, and holds the application's
    token between calls.

    ``account_id`` and ``application_id`` are your Veloquix account id and your bot's application id.
    ``client_id`` and ``client_secret`` are the application's, from its page in the portal; keep the
    secret in your server's secret store. Pass ``token_provider`` instead of those two to get the
    application token your own way. ``endpoint`` is where calls are started and ``authority`` is where
    application tokens come from; leave both alone unless Veloquix tells you otherwise. ``timeout`` is
    how long to wait for Veloquix, in seconds, and ``transport`` sends the requests instead of
    :mod:`urllib`. Raises OutboundCallError when the configuration is incomplete.
    """

    def __init__(
        self,
        *,
        account_id: str | int | None = None,
        application_id: str | None = None,
        client_id: str | None = None,
        client_secret: str | None = None,
        token_provider: Callable[[], str] | None = None,
        endpoint: str = DEFAULT_ENDPOINT,
        authority: str = DEFAULT_AUTHORITY,
        timeout: float = 15.0,
        transport: Transport | None = None,
    ) -> None:
        account = "" if account_id is None else str(account_id).strip()
        application = (application_id or "").strip()
        if not (account and application):
            raise OutboundCallError("Set account_id and application_id: the bot that places the call.")
        if token_provider is None and not (_given(client_id) and _given(client_secret)):
            raise OutboundCallError(
                "Set client_id and client_secret, from the application's page in the portal "
                "(or token_provider)."
            )

        base = (endpoint if _given(endpoint) else DEFAULT_ENDPOINT).rstrip("/")
        self._url = (
            f"{base}/v1/accounts/{urllib.parse.quote(account, safe='')}"
            f"/applications/{urllib.parse.quote(application, safe='')}/outbound/calls"
        )
        self._authority = (authority if _given(authority) else DEFAULT_AUTHORITY).rstrip("/")
        self._client_id = client_id or ""
        self._client_secret = client_secret or ""
        self._token_provider = token_provider
        self._timeout = timeout
        self._transport = transport or _urllib_transport
        self._lock = threading.Lock()
        self._token: str | None = None
        self._token_expires = 0.0

    def start(
        self,
        to: str,
        from_number: str,
        *,
        timeout_seconds: int = 30,
        detect_answering_machine: bool = True,
        action_name: str | None = None,
    ) -> StartedCall:
        """Start the call and return as soon as it is ringing out, not when it is answered.

        ``to`` is the number to call and ``from_number`` the caller ID, one of the bot's own voice
        numbers; both in E.164 form. ``timeout_seconds`` is how long to let it ring, 1 to 120 seconds;
        keep it short enough to stay out of voicemail. ``detect_answering_machine`` is whether to work
        out, once the call is answered, if a person or a machine picked up. ``action_name`` is the action
        name your handler sees for this dial.

        Raises OutboundCallError when Veloquix did not start the call, or could not be reached. This
        makes a blocking network call; use ``astart`` from async code.
        """
        if not (_given(to) and _given(from_number)):
            raise OutboundCallError(
                "to and from_number are both required: the number to call, and the bot's number to call from."
            )

        sent: dict[str, Any] = {
            "to": to,
            "from": from_number,
            "timeout": timeout_seconds,
            "useAMD": detect_answering_machine,
        }
        if _given(action_name):
            sent["name"] = action_name
        body = json.dumps(sent, separators=(",", ":")).encode("utf-8")

        status, text = self._post(body, fresh=False)
        if status == 401:
            # The token may have been revoked or outlived its welcome: once more with a new one.
            status, text = self._post(body, fresh=True)

        if status in (200, 202):
            started = _parse(text) or {}
            conversation = started.get("conversationId")
            if not isinstance(conversation, str) or not conversation:
                raise OutboundCallError("Veloquix answered without a conversation.", status)
            connection = started.get("connectionId")
            return StartedCall(
                conversation_id=conversation,
                connection_id=connection if isinstance(connection, str) else None,
            )
        if status == 400:
            raise OutboundCallError(f"Veloquix did not start the call (400): {_clip(text)}", 400)
        if status == 401:
            raise OutboundCallError(
                "Veloquix refused the application's token (401). Check the client id and secret.", 401
            )
        if status == 403:
            raise OutboundCallError(
                "Veloquix refused the call (403): the client id and secret belong to a different "
                "application than account_id and application_id name.",
                403,
            )
        if status == 503:
            raise OutboundCallError(
                "Veloquix could not start the call right now (503). Try again shortly.", 503
            )
        raise OutboundCallError(f"Starting the call failed ({status}): {_clip(text)}", status)

    async def astart(
        self,
        to: str,
        from_number: str,
        *,
        timeout_seconds: int = 30,
        detect_answering_machine: bool = True,
        action_name: str | None = None,
    ) -> StartedCall:
        """Start the call like ``start``, without blocking the event loop."""
        return await asyncio.to_thread(
            self.start,
            to,
            from_number,
            timeout_seconds=timeout_seconds,
            detect_answering_machine=detect_answering_machine,
            action_name=action_name,
        )

    def _post(self, body: bytes, *, fresh: bool) -> tuple[int, str]:
        headers = {
            "Content-Type": "application/json",
            "Accept": "application/json",
            "Authorization": f"Bearer {self._bearer(fresh=fresh)}",
        }
        return self._send(self._url, headers, body)

    def _bearer(self, *, fresh: bool) -> str:
        if self._token_provider is not None:
            return self._token_provider()
        with self._lock:
            if not fresh and self._token is not None and self._token_expires > time.monotonic():
                return self._token
            self._token = None
            form = urllib.parse.urlencode(
                {
                    "grant_type": "client_credentials",
                    "client_id": self._client_id,
                    "client_secret": self._client_secret,
                }
            ).encode()
            headers = {"Content-Type": "application/x-www-form-urlencoded", "Accept": "application/json"}
            status, text = self._send(f"{self._authority}/connect/token", headers, form)
            granted = _parse(text) or {}
            token = granted.get("access_token")
            if status != 200 or not isinstance(token, str) or not token:
                why = _words(granted.get("error_description")) or _words(granted.get("error")) or _clip(text)
                raise OutboundCallError(
                    f"Veloquix would not issue a token for the application ({status}): {why}", status
                )
            expires_in = granted.get("expires_in")
            seconds = 300.0
            if isinstance(expires_in, int | float) and not isinstance(expires_in, bool):
                seconds = float(expires_in)
            # Renewed a minute early, so a token is never used in its last moments.
            self._token, self._token_expires = token, time.monotonic() + max(seconds - 60.0, 0.0)
            return token

    def _send(self, url: str, headers: Mapping[str, str], body: bytes) -> tuple[int, str]:
        try:
            return self._transport("POST", url, headers, body, self._timeout)
        except OutboundCallError:
            raise
        except Exception as failure:
            origin = "{0.scheme}://{0.netloc}".format(urllib.parse.urlsplit(url))
            raise OutboundCallError(f"Veloquix could not be reached at {origin}: {failure}") from failure


def _urllib_transport(
    method: str, url: str, headers: Mapping[str, str], body: bytes, timeout: float
) -> tuple[int, str]:
    request = urllib.request.Request(url, data=body, headers=dict(headers), method=method)
    try:
        with urllib.request.urlopen(request, timeout=timeout) as response:
            return response.status, response.read().decode("utf-8", "replace")
    except urllib.error.HTTPError as refusal:
        return refusal.code, refusal.read().decode("utf-8", "replace")


def _given(text: str | None) -> bool:
    return isinstance(text, str) and bool(text.strip())


def _parse(text: str) -> dict[str, Any] | None:
    try:
        parsed = json.loads(text)
    except ValueError:
        return None
    return parsed if isinstance(parsed, dict) else None


def _words(value: Any) -> str | None:
    return value if isinstance(value, str) else None


def _clip(text: str) -> str:
    return text.strip()[:300]
