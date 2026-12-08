"""Secrets and files are fetched from BotRunner over HTTP; a local server stands in for it here."""

from __future__ import annotations

import asyncio
import json
import threading
from collections.abc import Iterator
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from typing import Any

import pytest

from veloquix_botrunner import BotRunnerError, Conversation

from . import fixtures

CONVERSATION_ID = "00000000-0000-0000-0000-000000000001"


class FakeBotRunner(BaseHTTPRequestHandler):
    requests: list[dict[str, Any]]
    sealed: dict[str, str]

    def do_POST(self) -> None:
        body = json.loads(self.rfile.read(int(self.headers["Content-Length"])))
        self._record(body)
        if self.headers["Authorization"] != "Bearer app-token":
            self._reply(403, b"wrong token", "text/plain")
            return
        secrets = {name: self.sealed[name] for name in body["names"]}
        self._reply(200, json.dumps({"secrets": secrets}).encode(), "application/json")

    def do_GET(self) -> None:
        self._record(None)
        if self.path.endswith("/files/docs/missing.md"):
            self._reply(404, b"no such file", "text/plain")
        else:
            self._reply(200, "# Devoluciones ✓".encode(), "text/markdown; charset=utf-8")

    def log_message(self, format: str, *args: Any) -> None:
        pass

    def _record(self, body: Any) -> None:
        self.requests.append(
            {"method": self.command, "path": self.path, "token": self.headers["Authorization"], "body": body}
        )

    def _reply(self, status: int, content: bytes, content_type: str) -> None:
        self.send_response(status)
        self.send_header("Content-Type", content_type)
        self.send_header("Content-Length", str(len(content)))
        self.end_headers()
        self.wfile.write(content)


@pytest.fixture
def botrunner() -> Iterator[str]:
    FakeBotRunner.requests = []
    FakeBotRunner.sealed = {
        secret["name"]: secret["sealed"] for secret in fixtures.read_json("secrets.json")["secrets"]
    }
    server = ThreadingHTTPServer(("127.0.0.1", 0), FakeBotRunner)
    thread = threading.Thread(target=server.serve_forever, daemon=True)
    thread.start()
    try:
        yield f"http://127.0.0.1:{server.server_address[1]}/"
    finally:
        server.shutdown()
        server.server_close()
        thread.join()


def conversation_at(url: str | None) -> Conversation:
    body = fixtures.read_json("requests/chat-answer.json")
    body["botRunnerUrl"] = url
    return Conversation.from_json(json.dumps(body))


def test_secrets_are_fetched_and_opened(botrunner: str) -> None:
    conversation = conversation_at(botrunner)

    assert conversation.get_secret("app-token", "crm-key") == "s3cr3t-value"
    assert conversation.get_secrets("app-token", ["crm-key", "greeting", "crm-key"]) == {
        "crm-key": "s3cr3t-value",
        "greeting": "héllo wörld ✓",
    }
    assert FakeBotRunner.requests == [
        {
            "method": "POST",
            "path": f"/v1/conversations/{CONVERSATION_ID}/secrets",
            "token": "Bearer app-token",
            "body": {"names": ["crm-key"]},
        },
        {
            "method": "POST",
            "path": f"/v1/conversations/{CONVERSATION_ID}/secrets",
            "token": "Bearer app-token",
            "body": {"names": ["crm-key", "greeting"]},
        },
    ]


def test_files_are_fetched_with_each_segment_escaped(botrunner: str) -> None:
    conversation = conversation_at(botrunner.rstrip("/"))

    file = conversation.get_file("app-token", "/docs/returns policy #2.md")

    assert file.path == "/docs/returns policy #2.md"
    assert file.content_type == "text/markdown; charset=utf-8"
    assert file.as_text() == "# Devoluciones ✓"
    assert FakeBotRunner.requests[0]["method"] == "GET"
    assert (
        FakeBotRunner.requests[0]["path"]
        == f"/v1/conversations/{CONVERSATION_ID}/files/docs/returns%20policy%20%232.md"
    )


def test_async_variants_do_the_same(botrunner: str) -> None:
    conversation = conversation_at(botrunner)

    async def fetch() -> tuple[str, dict[str, str], str]:
        return (
            await conversation.aget_secret("app-token", "empty"),
            await conversation.aget_secrets("app-token", ["crm-key"]),
            (await conversation.aget_file("app-token", "docs/returns.md")).as_text(),
        )

    assert asyncio.run(fetch()) == ("", {"crm-key": "s3cr3t-value"}, "# Devoluciones ✓")


def test_refusals_and_missing_urls_raise(botrunner: str) -> None:
    conversation = conversation_at(botrunner)

    with pytest.raises(BotRunnerError, match="403 Forbidden"):
        conversation.get_secret("someone-else", "crm-key")
    with pytest.raises(BotRunnerError, match="404 Not Found"):
        conversation.get_file("app-token", "docs/missing.md")
    with pytest.raises(BotRunnerError, match="not available"):
        conversation_at(None).get_secret("app-token", "crm-key")
    with pytest.raises(BotRunnerError, match="not available"):
        conversation_at("file:///etc").get_file("app-token", "passwd")
