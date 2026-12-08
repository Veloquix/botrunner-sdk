from __future__ import annotations

import asyncio
import json
from dataclasses import dataclass
from typing import Any

import pytest

from veloquix_botrunner import (
    BotRouter,
    BotRunnerError,
    ChannelType,
    Conversation,
    ConversationEnded,
    Languages,
    LlmChat,
    MessageCatalog,
    placeholder,
)

from . import fixtures


def chat() -> Conversation:
    return Conversation.from_json(fixtures.read("requests/chat-answer.json"))


def call() -> Conversation:
    return Conversation.from_json(fixtures.read("requests/call-received.json"))


def response(conversation: Conversation) -> Any:
    return json.loads(conversation.to_response_json())


@dataclass
class Order:
    id: int
    items: list[str]


def test_nothing_changed_sends_no_updates() -> None:
    answer = response(chat())

    assert answer["actions"] == []
    assert answer["dataUpdates"] == []


def test_variables_read_and_convert() -> None:
    variables = chat().variables

    assert variables["customer.tier"] == "gold"
    assert variables.get("missing") is None
    assert variables.get("missing", "fallback") == "fallback"
    assert variables.get_int("FailureCount") == 2
    assert variables.get_bool("user.verified") is True
    assert variables.get_int("missing") == 0
    assert variables.get_int("customer.tier", -1) == -1
    assert "pin" in variables
    assert "order" in list(variables)
    with pytest.raises(KeyError):
        variables["missing"]

    order = variables.get_json("order")
    assert order["id"] == 42
    assert order["items"] == ["tea", "cups"]


def test_variables_write_and_round_trip() -> None:
    variables = chat().variables

    variables.set("order", Order(7, ["mug"]))
    variables.set("ratio", 1.5)
    variables.set("whole", 3.0)
    variables.set("flag", True)
    variables.set("nested", {"a": [1, 2]})
    variables["pin"] = "9999"
    variables["customer.tier"] = None

    assert variables.get_json("order")["id"] == 7
    assert variables["ratio"] == "1.5"
    assert variables.get_float("ratio") == 1.5
    assert variables["whole"] == "3"
    assert variables["flag"] == "true"
    assert variables["nested"] == '{"a":[1,2]}'
    assert variables.is_sensitive("pin")
    assert "customer.tier" not in variables


def test_setting_the_same_value_is_not_a_change() -> None:
    conversation = chat()
    conversation.variables["customer.tier"] = "gold"
    conversation.tags.add("vip")

    assert response(conversation)["dataUpdates"] == []


def test_set_replaces_flags_and_plain_assignment_keeps_them() -> None:
    conversation = chat()
    conversation.variables["pin"] = "0000"
    conversation.variables.set("customer.tier", "gold")

    (update,) = response(conversation)["dataUpdates"]
    assert update == {
        "type": "SetVariables",
        "variables": {
            "pin": {"value": "0000", "isSensitive": True, "availableToAgent": False},
            "customer.tier": {"value": "gold", "isSensitive": False, "availableToAgent": False},
        },
    }


def test_language_defaults_and_validates() -> None:
    conversation = call()

    assert conversation.language == "en-US"
    assert "CurrentLanguage" not in conversation.variables
    conversation.language = Languages.Spanish.MEXICO
    assert conversation.variables["CurrentLanguage"] == "es-MX"
    with pytest.raises(BotRunnerError):
        conversation.language = " "


def test_settings_clear_when_unset() -> None:
    conversation = chat()
    conversation.parking_minutes = 20
    conversation.parking_minutes = None
    conversation.time_zone = "  "

    assert conversation.parking_minutes is None
    assert conversation.time_zone is None
    assert "ParkingMinutes" not in conversation.variables


def test_expect_contacts_appends_without_duplicates() -> None:
    conversation = chat()
    conversation.expect_contacts("+15551230001", " Dana@Example.test ", "dana@example.test", "")

    assert conversation.variables["ExpectedContacts"] == "+15551230001,Dana@Example.test"


def test_text_reads_the_catalog_in_the_conversation_language() -> None:
    messages = MessageCatalog().add("greeting", "en-US", "Hello").add("greeting", "es-MX", "Hola")
    conversation = Conversation.from_json(fixtures.read("requests/chat-answer.json"), messages=messages)

    assert conversation.text("greeting") == "Hola"
    with pytest.raises(BotRunnerError):
        conversation.text("farewell")


def test_ask_on_a_channel_that_is_not_open_raises() -> None:
    with pytest.raises(BotRunnerError):
        call().ask("q", "Hi?", channel=ChannelType.CHAT)
    with pytest.raises(BotRunnerError):
        chat().ask("q", "Hi?", channel=ChannelType.PHONE)
    chat().ask("q", "Hi?", channel=ChannelType.SMS)


def test_incomplete_actions_are_rejected() -> None:
    conversation = call()
    conversation.add(LlmChat(name="chat"))

    with pytest.raises(BotRunnerError, match="chat"):
        conversation.to_response_json()


def test_placeholders_use_botrunner_syntax() -> None:
    assert placeholder.variable("name") == "$V{name}"
    assert placeholder.secret("crm-key") == "$S{crm-key}"


def test_unreadable_bodies_raise() -> None:
    for body in ["{ nope", "null", "[]", '{"conversationId": 5}', '{"isActive": "yes"}']:
        with pytest.raises(BotRunnerError):
            Conversation.from_json(body)


def test_unknown_properties_are_ignored() -> None:
    body = fixtures.read_json("requests/call-received.json")
    body["somethingNew"] = {"a": 1}
    body["primaryConnection"]["activity"] = {"lastHeard": "2026-06-15T14:00:00Z"}
    body["state"]["somethingNew"] = [1, 2]

    conversation = Conversation.from_json(json.dumps(body))

    assert conversation.channel == ChannelType.PHONE
    assert conversation.user_number == "+15551230001"


def test_router_picks_event_then_start_then_action_then_fallback() -> None:
    hits: list[str] = []
    router = BotRouter()

    @router.on_event(ConversationEnded)
    def ended(_: Conversation) -> None:
        hits.append("ended")

    @router.on_start
    def start(_: Conversation) -> None:
        hits.append("start")

    @router.on("ask-name")
    async def name(_: Conversation) -> None:
        hits.append("name")

    router.otherwise(lambda _: hits.append("fallback"))

    async def run(conversation: Conversation) -> None:
        result = router(conversation)
        if asyncio.iscoroutine(result):
            await result

    asyncio.run(run(call()))
    asyncio.run(run(chat()))
    asyncio.run(run(Conversation.from_json(fixtures.read("requests/ready.json"))))
    ended_body = (
        '{"conversationId":"00000000-0000-0000-0000-000000000001","lastAction":"ask-name",'
        '"state":{"type":"ConversationEnded","byUser":true}}'
    )
    asyncio.run(run(Conversation.from_json(ended_body)))

    assert hits == ["start", "name", "fallback", "ended"]
