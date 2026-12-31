from __future__ import annotations

from datetime import UTC, datetime
from decimal import Decimal
from typing import TypeVar
from uuid import UUID

from veloquix_botrunner import (
    Answerer,
    BotEvent,
    CallReceived,
    ChannelClosed,
    ChannelType,
    ConnectCallFinished,
    ConnectCallOutcome,
    ConnectionMade,
    ConnectionMissed,
    ConversationEnded,
    DTMFAnswerReceived,
    InvalidAnswerReceived,
    InvalidReason,
    ListenerTriggered,
    LLMComplete,
    LLMToolCalls,
    MessageRecorded,
    MissedReason,
    NLPAnalysisComplete,
    NLPAnswerReceived,
    NumericAnswerReceived,
    OutboundCallStarted,
    QueueCallbackAnswered,
    QueueCallbackRefusal,
    QueueCallbackRefused,
    QueueCallbackScheduled,
    QueueConnected,
    QueueEntered,
    QueueLeft,
    QueueLeftReason,
    SMSReceived,
    Speaker,
    Stalled,
    StringAnswerReceived,
    UnknownEvent,
    UtteranceTranslated,
    ValidationFailure,
    YesNoAnswerReceived,
)
from veloquix_botrunner import events as events_module
from veloquix_botrunner._wire import EMPTY_ID
from veloquix_botrunner.events import parse_event

from . import fixtures

E = TypeVar("E", bound=BotEvent)

EVENTS = [parse_event(item) for item in fixtures.read_json("events.json")]


def single(kind: type[E]) -> E:
    return next(event for event in EVENTS if isinstance(event, kind))


def test_every_known_event_is_recognized() -> None:
    unknown = [event for event in EVENTS if isinstance(event, UnknownEvent)]

    assert len(EVENTS) == 49
    assert len(unknown) == 1
    assert all(event.type for event in EVENTS)


def test_every_event_class_can_be_parsed() -> None:
    def concrete(kind: type[BotEvent]) -> set[type[BotEvent]]:
        # A slotted dataclass replaces the class it decorates, and the replaced one can linger in
        # __subclasses__ until it is collected, so only classes the module still exposes count.
        found = set()
        for child in kind.__subclasses__():
            if getattr(events_module, child.__name__, None) is child:
                found |= concrete(child) or {child}
        return found

    assert concrete(BotEvent) - {UnknownEvent} == set(events_module._EVENT_TYPES.values())


def test_unknown_event_keeps_what_it_can() -> None:
    unknown = single(UnknownEvent)

    assert unknown.type == "SomethingFromTheFuture"
    assert unknown.channel == ChannelType.CHAT
    assert unknown.connection_id == UUID("00000000-0000-0000-0000-000000000002")
    assert unknown.raw["shiny"] is True


def test_answers_carry_their_values() -> None:
    number = single(NumericAnswerReceived)
    assert number.value == Decimal("42.5")
    assert number.used_keypad
    assert number.validation_failures == [ValidationFailure.ABOVE_MAX_LENGTH]
    assert number.question_name == "q"
    assert number.channel == ChannelType.PHONE
    assert number.timestamp == datetime(2026, 6, 15, 14, 5, 0, tzinfo=UTC)

    assert single(StringAnswerReceived).value == "hello"
    assert single(YesNoAnswerReceived).value is True
    assert single(DTMFAnswerReceived).key == "2"
    assert single(InvalidAnswerReceived).reason == InvalidReason.SILENCE

    nlp = single(NLPAnswerReceived)
    assert nlp.reply == "wants to cancel"
    assert nlp.intent == "cancel"
    assert nlp.entities["orderId"] == "42"
    assert nlp.confidence is not None
    assert nlp.confidence.answer == "medium"


def test_conversation_events_carry_their_details() -> None:
    call = single(CallReceived)
    assert call.may_be_junk
    assert call.sip_headers["X-A"] == "1"
    assert call.transferred_from is not None
    assert call.transferred_from.reason == "billing question"

    assert single(OutboundCallStarted).answerer == Answerer.HUMAN
    assert single(SMSReceived).text == "hi"
    assert single(ChannelClosed).channel == ChannelType.SMS
    assert single(Stalled).max_idle_seconds == 30
    assert single(ConnectionMissed).reason == MissedReason.CLOSED
    assert single(ConnectionMade).answerer == Answerer.NOT_CHECKED
    assert single(ConnectCallFinished).outcome == ConnectCallOutcome.CONNECTED
    assert single(ConnectCallFinished).connection_id == UUID("00000000-0000-0000-0000-000000000003")
    assert single(ListenerTriggered).keyword == "supervisor"
    assert single(UtteranceTranslated).translation == "hello"
    assert single(MessageRecorded).seconds == 23

    ended = single(ConversationEnded)
    assert ended.by_user
    assert ended.parked_until == datetime(2026, 6, 15, 14, 30, 0, tzinfo=UTC)
    assert ended.transferred_to == UUID("00000000-0000-0000-0000-000000000061")


def test_queue_events_carry_their_details() -> None:
    entered = single(QueueEntered)
    assert entered.position == 3
    assert entered.estimated_wait_seconds == 240
    assert entered.callback_offered

    assert single(QueueCallbackRefused).reason == QueueCallbackRefusal.INVALID_NUMBER
    assert single(QueueLeft).reason == QueueLeftReason.QUEUE_FULL
    assert single(QueueCallbackScheduled).offered_by_bot_runner
    assert single(QueueCallbackAnswered).attempt == 2
    assert single(QueueConnected).agent_id == UUID("00000000-0000-0000-0000-000000000090")


def test_llm_outcomes_are_flattened() -> None:
    completions = [event for event in EVENTS if isinstance(event, LLMComplete)]
    outcomes = [event.outcome for event in completions if event.outcome is not None]
    assert len(outcomes) == 4

    assert outcomes[0].code == "BOOKED"
    assert outcomes[0].values["day"] == "Tuesday"
    assert outcomes[0].values["time"] == "15:00"
    assert not outcomes[0].is_failure

    assert outcomes[1].is_failure
    assert outcomes[1].text == "timed out"

    assert outcomes[2].json == '{"priority":"high"}'
    assert outcomes[3].code == "DONE"
    assert outcomes[3].values == {}

    assert completions[0].transcript[0].speaker == Speaker.LLM
    assert completions[0].transcript[0].chat == "booking"

    calls = single(LLMToolCalls)
    assert calls.calls[0].name == "findSlots"
    assert calls.calls[0].parameters["day"] == "Tuesday"

    assert single(NLPAnalysisComplete).reply == "billing"


def test_unknown_enum_values_do_not_break_parsing() -> None:
    missed = parse_event({"type": "ConnectionMissed", "reason": "SolarFlare"})

    assert isinstance(missed, ConnectionMissed)
    assert missed.reason == MissedReason.UNKNOWN


def test_a_connect_call_outcome_this_sdk_does_not_know_is_never_read_as_connected() -> None:
    finished = parse_event({"type": "ConnectCallFinished", "outcome": "SolarFlare"})

    assert isinstance(finished, ConnectCallFinished)
    assert finished.outcome == ConnectCallOutcome.UNKNOWN
    assert finished.connection_id == EMPTY_ID


def test_type_is_found_anywhere_and_without_regard_to_case() -> None:
    event = parse_event({"text": "hi", "extra": {"ignored": True}, "TYPE": "smsreceived", "Channel": "sms"})

    assert isinstance(event, SMSReceived)
    assert event.text == "hi"
    assert event.channel == ChannelType.SMS


def test_events_can_be_matched() -> None:
    def describe(event: BotEvent) -> str:
        match event:
            case StringAnswerReceived(value, question_name="q"):
                return f"text {value}"
            case NumericAnswerReceived(value):
                return f"number {value}"
            case ConnectionMissed(MissedReason.CLOSED):
                return "closed"
            case LLMComplete(outcome) if outcome is not None and outcome.is_failure:
                return "failed"
            case UnknownEvent(type):
                return f"unknown {type}"
            case _:
                return "other"

    described = [describe(event) for event in EVENTS]

    assert described[:2] == ["number 42.5", "text hello"]
    assert "closed" in described
    assert "failed" in described
    assert described[-1] == "unknown SomethingFromTheFuture"
