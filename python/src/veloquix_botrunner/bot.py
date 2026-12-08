"""Receives webhook calls from BotRunner."""

from __future__ import annotations

import asyncio
import inspect
import logging
from collections.abc import Awaitable, Callable, Iterable, MutableMapping
from dataclasses import dataclass
from http import HTTPStatus
from typing import Any, ClassVar
from urllib.parse import urlsplit

from ._token import DEFAULT_AUTHORITY, TokenValidator
from .conversation import Conversation
from .errors import BotRunnerError
from .messages import MessageCatalog
from .router import Handler

_log = logging.getLogger("veloquix_botrunner")

AsgiApp = Callable[
    [
        MutableMapping[str, Any],
        Callable[[], Awaitable[MutableMapping[str, Any]]],
        Callable[[MutableMapping[str, Any]], Awaitable[None]],
    ],
    Awaitable[None],
]
"""An ASGI 3 application."""

WsgiApp = Callable[[dict[str, Any], Callable[..., Any]], Iterable[bytes]]
"""A WSGI application."""


@dataclass(frozen=True, slots=True)
class WebhookResult:
    """What to send back to BotRunner: an HTTP status and, on success, a JSON body."""

    content_type: ClassVar[str] = "application/json"

    status_code: int
    body: str | None = None


class BotRunner:
    """Handles webhook calls from BotRunner: checks the caller, runs your handler, and produces the reply.

    ``account_id`` and ``application_id`` are your Veloquix account id and your bot's application id;
    calls for any other account or application are refused. When one endpoint serves several bots, pass
    ``authorize`` instead: it receives the call's account id and application id and returns true to
    accept it, replacing the two fixed ids. ``authority`` is who issues BotRunner's credentials; leave it
    alone unless Veloquix tells you otherwise. ``messages`` is the bot's wording by key and language; see
    ``Conversation.text``.

    Use ``asgi`` or ``wsgi`` to serve the webhook from a web framework, or call ``handle`` or
    ``handle_async`` yourself from anything else that can receive an HTTP POST, such as a serverless
    function. Raises BotRunnerError when the configuration is incomplete.
    """

    def __init__(
        self,
        *,
        account_id: str | int | None = None,
        application_id: str | None = None,
        authorize: Callable[[str, str], bool] | None = None,
        authority: str = DEFAULT_AUTHORITY,
        messages: MessageCatalog | None = None,
    ) -> None:
        self._account_id = "" if account_id is None else str(account_id).strip()
        self._application_id = (application_id or "").strip()
        self._authorize = authorize
        self.messages = messages if messages is not None else MessageCatalog()

        if authorize is None and not (self._account_id and self._application_id):
            raise BotRunnerError("Set account_id and application_id (or authorize) before starting the bot.")

        url = urlsplit(authority or "")
        if url.scheme != "https" or not url.netloc:
            raise BotRunnerError("authority must be an https URL.")

        self._tokens = TokenValidator(authority, self._accepts)

    def handle(self, authorization: str | None, body: bytes | str, handler: Handler) -> WebhookResult:
        """Process one call. Pass the request's ``Authorization`` header and its body.

        Returns 401 when the caller is not BotRunner or the call is for another bot, 400 when the body is
        unreadable, and 200 with the reply otherwise. Exceptions from your handler are not caught. The
        handler must not be ``async`` here: a BotRunnerError is raised if it is. Use ``handle_async``
        for those.
        """
        conversation = self._open(authorization, body)
        if isinstance(conversation, WebhookResult):
            return conversation

        result = handler(conversation)
        if inspect.isawaitable(result):
            if inspect.iscoroutine(result):
                result.close()
            raise BotRunnerError(
                "An async handler needs handle_async or asgi; handle and wsgi run sync handlers."
            )

        return WebhookResult(200, conversation.to_response_json())

    async def handle_async(
        self, authorization: str | None, body: bytes | str, handler: Handler
    ) -> WebhookResult:
        """Process one call like ``handle``, from async code. The handler may be sync or ``async``.

        The caller is checked on a worker thread, so the event loop is not blocked while keys are fetched.
        """
        conversation = await asyncio.to_thread(self._open, authorization, body)
        if isinstance(conversation, WebhookResult):
            return conversation

        result = handler(conversation)
        if inspect.isawaitable(result):
            await result

        return WebhookResult(200, conversation.to_response_json())

    def asgi(self, handler: Handler) -> AsgiApp:
        """Return an ASGI application that answers BotRunner's POSTs with your handler.

        Route or mount it in FastAPI or Starlette at the path you give Veloquix as your bot's webhook, or
        run it directly with an ASGI server. The handler may be sync or ``async``.
        """
        return _AsgiApplication(self, handler)

    def wsgi(self, handler: Handler) -> WsgiApp:
        """Return a WSGI application that answers BotRunner's POSTs with your handler.

        Mount it in Flask or Django at the path you give Veloquix as your bot's webhook, or run it
        directly with a WSGI server. The handler must not be ``async``.
        """

        def app(environ: dict[str, Any], start_response: Callable[..., Any]) -> Iterable[bytes]:
            if environ.get("REQUEST_METHOD") != "POST":
                result = WebhookResult(405)
            else:
                try:
                    length = int(environ.get("CONTENT_LENGTH") or 0)
                except ValueError:
                    length = 0
                body = environ["wsgi.input"].read(length) if length > 0 else b""
                result = self.handle(environ.get("HTTP_AUTHORIZATION"), body, handler)

            content = (result.body or "").encode("utf-8")
            headers = [("Content-Length", str(len(content)))]
            if result.body is not None:
                headers.append(("Content-Type", WebhookResult.content_type))
            if result.status_code == 405:
                headers.append(("Allow", "POST"))

            status = HTTPStatus(result.status_code)
            start_response(f"{status.value} {status.phrase}", headers)
            return [content]

        return app

    def _open(self, authorization: str | None, body: bytes | str) -> Conversation | WebhookResult:
        caller = self._tokens.validate(authorization)
        if caller is None:
            return WebhookResult(401)

        try:
            return Conversation.from_json(
                body,
                account_id=caller.account_id,
                application_id=caller.application_id,
                messages=self.messages,
            )
        except BotRunnerError:
            _log.warning("BotRunner webhook refused: the request body could not be read.", exc_info=True)
            return WebhookResult(400)

    def _accepts(self, account_id: str, application_id: str) -> bool:
        if self._authorize is not None:
            return self._authorize(account_id, application_id)
        return (
            self._account_id.lower() == account_id.lower()
            and self._application_id.lower() == application_id.lower()
        )


class _AsgiApplication:
    """The ASGI application behind ``BotRunner.asgi``.

    It is an object rather than a function so that routers which tell the two apart treat it as an
    application.
    """

    def __init__(self, bot: BotRunner, handler: Handler) -> None:
        self._bot = bot
        self._handler = handler

    async def __call__(
        self,
        scope: MutableMapping[str, Any],
        receive: Callable[[], Awaitable[MutableMapping[str, Any]]],
        send: Callable[[MutableMapping[str, Any]], Awaitable[None]],
    ) -> None:
        if scope["type"] == "lifespan":
            while True:
                message = await receive()
                if message["type"] == "lifespan.startup":
                    await send({"type": "lifespan.startup.complete"})
                elif message["type"] == "lifespan.shutdown":
                    await send({"type": "lifespan.shutdown.complete"})
                    return
        if scope["type"] != "http":
            return

        if scope["method"] != "POST":
            result = WebhookResult(405)
        else:
            headers = {name.lower(): value for name, value in scope.get("headers", [])}
            authorization = headers.get(b"authorization", b"").decode("latin-1")

            body = bytearray()
            while True:
                message = await receive()
                if message["type"] == "http.disconnect":
                    return
                body += message.get("body", b"")
                if not message.get("more_body", False):
                    break

            result = await self._bot.handle_async(authorization, bytes(body), self._handler)

        content = (result.body or "").encode("utf-8")
        response_headers = [(b"content-length", str(len(content)).encode("ascii"))]
        if result.body is not None:
            response_headers.append((b"content-type", WebhookResult.content_type.encode("ascii")))
        if result.status_code == 405:
            response_headers.append((b"allow", b"POST"))

        await send({"type": "http.response.start", "status": result.status_code, "headers": response_headers})
        await send({"type": "http.response.body", "body": content})
