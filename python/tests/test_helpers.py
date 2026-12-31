from __future__ import annotations

import importlib.util
import sys
from datetime import date
from pathlib import Path

import pytest

from veloquix_botrunner import (
    AllowedInput,
    BotAction,
    BotRunnerError,
    ChannelType,
    CloseStrategy,
    ConnectCallOutcome,
    ConnectionAction,
    ConversationStrategy,
    Documentation,
    DocumentationFile,
    InputMode,
    Languages,
    MissedReason,
    OutcomeData,
    Prompt,
    PromptFile,
    Question,
    Tool,
    Trigger,
    date_from_digits,
)
from veloquix_botrunner._secrets import open_secret
from veloquix_botrunner._wire import to_wire

from . import fixtures


def test_secrets_open_with_the_conversation_key() -> None:
    fixture = fixtures.read_json("secrets.json")
    key = fixture["key"]

    for secret in fixture["secrets"]:
        assert open_secret(key, secret["name"], secret["sealed"]) == secret["value"]

    wrong = fixture["wrongName"]
    with pytest.raises(BotRunnerError):
        open_secret(key, wrong["name"], wrong["sealed"])
    with pytest.raises(BotRunnerError):
        open_secret(key, "crm-key", "not base64!")
    with pytest.raises(BotRunnerError):
        open_secret(None, "crm-key", fixture["secrets"][0]["sealed"])


def test_dates_match_the_shared_vectors() -> None:
    for vector in fixtures.read_json("dates.json"):
        text = vector["text"]
        earliest = date.fromisoformat(vector["earliest"]) if "earliest" in vector else None
        output = date_from_digits(text, earliest=earliest, latest=date.fromisoformat(vector["latest"]))

        assert output.result == vector["result"], f"'{text}' result"
        if "date" in vector:
            assert output.date is not None, f"'{text}' date"
            assert output.date.isoformat() == vector["date"], f"'{text}' date"
        if "alternate" in vector:
            assert output.alternate is not None, f"'{text}' alternate"
            assert output.alternate.isoformat() == vector["alternate"], f"'{text}' alternate"


def language_codes() -> list[str]:
    return sorted(
        code
        for group in vars(Languages).values()
        if isinstance(group, type)
        for name, code in vars(group).items()
        if name.isupper()
    )


def test_languages_match_the_shared_catalog() -> None:
    catalog = fixtures.read_json("../languages.json")
    expected = sorted(variant["code"] for language in catalog for variant in language["variants"])

    assert language_codes() == expected
    assert Languages.Spanish.MEXICO == "es-MX"
    assert Languages.English.UNITED_STATES == "en-US"


def test_languages_module_is_up_to_date() -> None:
    root = Path(__file__).resolve().parents[1]
    spec = importlib.util.spec_from_file_location(
        "generate_languages", root / "scripts" / "generate_languages.py"
    )
    assert spec is not None
    assert spec.loader is not None
    generator = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(generator)

    assert generator.OUTPUT.read_text(encoding="utf-8") == generator.render(
        fixtures.read_json("../languages.json")
    )


def test_every_action_and_part_has_its_own_wire_type() -> None:
    def subclasses(kind: type) -> set[type]:
        # A slotted dataclass replaces the class it decorates; the replaced one can linger in
        # __subclasses__ until it is collected, so only classes their module still exposes count.
        candidates: list[type] = kind.__subclasses__()
        children = [
            child
            for child in candidates
            if getattr(sys.modules[child.__module__], child.__name__, None) is child
        ]
        return {kind}.union(*(subclasses(child) for child in children))

    bases: set[type] = {BotAction, ConnectionAction, Question, AllowedInput, Tool, OutcomeData, Trigger}
    bases.add(ConversationStrategy)
    kinds = set().union(*(subclasses(base) for base in bases)) - bases
    kinds |= {Prompt, PromptFile, Documentation, DocumentationFile}

    assert len(kinds) > 50
    for kind in kinds:
        assert "_wire_type_" in vars(kind), f"{kind.__name__} has no wire type of its own"

    names = [vars(kind)["_wire_type_"] for kind in kinds]
    assert len(names) == len(set(names))


def test_enums_use_botrunner_names() -> None:
    assert to_wire(ChannelType.SMS) == "SMS"
    assert to_wire(InputMode.KEYPAD) == "DTMFAllowed"
    assert to_wire(CloseStrategy.KEEP_ALIVE_FOR_AGENT) == "KeepAliveForAgent"
    assert ChannelType("sms") is ChannelType.SMS
    assert ChannelType("nonsense") is ChannelType.UNKNOWN
    assert MissedReason("noanswer") is MissedReason.NO_ANSWER
    assert [to_wire(outcome) for outcome in ConnectCallOutcome] == [
        "Unknown",
        "Connected",
        "NoAnswer",
        "Refused",
        "Unavailable",
        "Closed",
        "NotFound",
        "CallerHungUp",
    ]
    assert ConnectCallOutcome("callerhungup") is ConnectCallOutcome.CALLER_HUNG_UP
    assert ConnectCallOutcome("nonsense") is ConnectCallOutcome.UNKNOWN
    assert InputMode("dtmfallowed") is InputMode.KEYPAD
