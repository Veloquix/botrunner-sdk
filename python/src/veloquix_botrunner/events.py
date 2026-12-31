"""The events BotRunner reports to a bot."""

from __future__ import annotations

from dataclasses import dataclass, field
from datetime import datetime
from decimal import Decimal
from typing import Any
from uuid import UUID

from ._well_known import LLM_FAILURE_CODE
from ._wire import EMPTY_ID, NO_TIME, WireEnum, from_wire, wire
from .enums import ChannelType
from .models import TranscriptLine


class InvalidReason(WireEnum):
    """Why an answer could not be used.

    ``NOISE``: something was heard, but it could not be recognized as speech. ``SILENCE``: the person
    did not answer in time. ``NO_MATCH``: the answer did not match anything the question accepts.
    """

    UNKNOWN = "Unknown"
    NOISE = "Noise"
    SILENCE = "Silence"
    NO_MATCH = "NoMatch"


class ValidationFailure(WireEnum):
    """A rule an otherwise usable answer broke."""

    UNKNOWN = "Unknown"
    BELOW_MIN_LENGTH = "BelowMinLength"
    ABOVE_MAX_LENGTH = "AboveMaxLength"
    FAILED_REGEX = "FailedRegex"
    NO_DECIMALS_ALLOWED = "NoDecimalsAllowed"
    WRONG_INTENT = "WrongIntent"
    LOW_CONFIDENCE = "LowConfidence"


class Answerer(WireEnum):
    """Who picked up a call the bot placed.

    ``UNSURE``: detection ran and could not decide. ``NOT_CHECKED``: the dial asked for no
    answering-machine detection.
    """

    UNKNOWN = "Unknown"
    HUMAN = "Human"
    MACHINE = "Machine"
    UNSURE = "Unsure"
    NOT_CHECKED = "NotChecked"


class MissedReason(WireEnum):
    """Why a call the bot placed did not connect.

    ``BUSY``: the other side declined the call or the line was busy. ``UNAVAILABLE``: nobody with the
    requested skill is reachable right now. ``CLOSED``: the requested skill is outside its opening hours.
    ``MISSING_SKILL``: the requested skill does not exist on the account.
    """

    UNKNOWN = "Unknown"
    NO_ANSWER = "NoAnswer"
    BUSY = "Busy"
    UNAVAILABLE = "Unavailable"
    CANCELLED = "Cancelled"
    CLOSED = "Closed"
    MISSING_SKILL = "MissingSkill"


class ConnectCallOutcome(WireEnum):
    """How a ConnectCall went.

    ``UNKNOWN``: an outcome this version of the SDK does not know; BotRunner never sends it.
    ``CONNECTED``: the caller and whoever answered are talking, and either of them hanging up ends the
    conversation. ``NO_ANSWER``: it rang out. ``REFUSED``: the call was declined, or the line was busy.
    ``UNAVAILABLE``: nobody could be rung: no agent holding the skill is reachable, the number is not one
    the account may call, or someone is already being rung or is on the call. ``CLOSED``: the skill is
    outside its opening hours, so nobody was rung. ``NOT_FOUND``: the account has no such skill or
    location, or the request named nothing to ring. ``CALLER_HUNG_UP``: the caller's call ended before
    anyone was joined to it.
    """

    UNKNOWN = "Unknown"
    CONNECTED = "Connected"
    NO_ANSWER = "NoAnswer"
    REFUSED = "Refused"
    UNAVAILABLE = "Unavailable"
    CLOSED = "Closed"
    NOT_FOUND = "NotFound"
    CALLER_HUNG_UP = "CallerHungUp"


class QueueCallbackRefusal(WireEnum):
    """Why a callback could not be scheduled.

    ``NOT_WAITING``: the conversation is not waiting in a queue, or agents are ringing right now.
    ``NOT_OFFERED``: the queue is not offering callbacks at the moment. ``INVALID_NUMBER``: the number is
    not usable.
    """

    UNKNOWN = "Unknown"
    NOT_WAITING = "NotWaiting"
    NOT_OFFERED = "NotOffered"
    INVALID_NUMBER = "InvalidNumber"
    QUEUE_UNAVAILABLE = "QueueUnavailable"


class QueueLeftReason(WireEnum):
    """Why a wait in a queue ended without an agent.

    ``LEFT``: you asked to leave. ``MAX_WAIT``: the queue's maximum wait passed. ``NO_AGENTS``: nobody
    who serves the queue is on shift. ``QUEUE_CLOSED``: the queue does not exist or is closed. ``ENDED``:
    another reason; see the event's detail. ``QUEUE_FULL``: the queue is full, so the caller never got in.
    """

    UNKNOWN = "Unknown"
    LEFT = "Left"
    MAX_WAIT = "MaxWait"
    NO_AGENTS = "NoAgents"
    QUEUE_CLOSED = "QueueClosed"
    QUEUE_UNAVAILABLE = "QueueUnavailable"
    ENDED = "Ended"
    QUEUE_FULL = "QueueFull"


@dataclass(slots=True, kw_only=True)
class BotEvent:
    """Something that happened in the conversation: the reason BotRunner is calling your bot.

    Match on the concrete class to decide what to do next. ``type`` is BotRunner's name for the event,
    e.g. ``CallReceived``. ``connection_id`` is the connection the event happened on, empty when it is not
    tied to one, and ``channel`` the channel it happened on, when it is tied to one.
    """

    type: str = ""
    connection_id: UUID = EMPTY_ID
    channel: ChannelType | None = None


@dataclass(slots=True, kw_only=True)
class UnknownEvent(BotEvent):
    """An event this version of the SDK does not know. Upgrade the SDK to handle it by class.

    ``raw`` is the event exactly as BotRunner sent it, as parsed JSON.
    """

    __match_args__ = ("type",)

    raw: dict[str, Any] = field(default_factory=dict)


# ---------------------------------------------------------------------------------------------------
# Answers


@dataclass(slots=True, kw_only=True)
class Answer(BotEvent):
    """The person answered a question. The concrete class says how the answer was read.

    ``question_name`` is the name of the question this answers and ``raw_text`` what the person said or
    typed, before interpretation. ``validation_failures`` lists the rules the answer broke and is empty
    when it is fully valid. ``used_keypad`` is true when the answer was keyed on the phone keypad rather
    than spoken.
    """

    question_name: str | None = None
    raw_text: str | None = None
    validation_failures: list[ValidationFailure] = field(default_factory=list)
    used_keypad: bool = wire("usedDTMF", default=False)
    timestamp: datetime = NO_TIME


@dataclass(slots=True, kw_only=True)
class NumericAnswerReceived(Answer):
    """A number was given."""

    __match_args__ = ("value",)

    value: Decimal = Decimal(0)


@dataclass(slots=True, kw_only=True)
class StringAnswerReceived(Answer):
    """Free text was given."""

    __match_args__ = ("value",)

    value: str | None = None


@dataclass(slots=True, kw_only=True)
class YesNoAnswerReceived(Answer):
    """A yes or a no was given."""

    __match_args__ = ("value",)

    value: bool = False


@dataclass(slots=True, kw_only=True)
class DTMFAnswerReceived(Answer):
    """A menu option was chosen, by key or by saying one of its keywords."""

    __match_args__ = ("key",)

    key: str | None = None


@dataclass(slots=True, kw_only=True)
class NLPConfidence:
    """Self-reported confidence; each member is "complete", "high", "medium", or "not"."""

    intent: str | None = None
    entities: str | None = None
    answer: str | None = None


@dataclass(slots=True, kw_only=True)
class NLPAnswerReceived(Answer):
    """The answer as interpreted by natural-language understanding.

    ``judgment`` holds notes on how the answer was read, ``reply`` the reply to the instructions you
    gave, and ``intent`` one of the intents you offered, or "none". ``entities`` are the extracted values
    by entity name; nested values are JSON text.
    """

    __match_args__ = ("intent",)

    judgment: str | None = None
    reply: str | None = wire("answer", default=None)
    intent: str | None = None
    entities: dict[str, str] = field(default_factory=dict)
    confidence: NLPConfidence | None = None


@dataclass(slots=True, kw_only=True)
class UserNeedsTime(Answer):
    """The person asked for a moment before answering."""


@dataclass(slots=True, kw_only=True)
class UserIsReady(Answer):
    """The person is back after asking for a moment."""


@dataclass(slots=True, kw_only=True)
class UserWantsHelp(Answer):
    """The person asked for help with the question."""


@dataclass(slots=True, kw_only=True)
class UserDoesntKnow(Answer):
    """The person said they do not know the answer."""


@dataclass(slots=True, kw_only=True)
class InvalidAnswerReceived(BotEvent):
    """The question got no usable answer; see ``reason``."""

    __match_args__ = ("reason",)

    question_name: str | None = None
    raw_text: str | None = None
    reason: InvalidReason = wire("invalidType", default=InvalidReason.UNKNOWN)
    timestamp: datetime = NO_TIME


# ---------------------------------------------------------------------------------------------------
# The conversation and its connections


@dataclass(slots=True, kw_only=True)
class BotTransferOrigin:
    """Where a transferred caller came from. ``reason`` is the handing-off bot's reason, in its words."""

    application_id: UUID = EMPTY_ID
    conversation_id: UUID = EMPTY_ID
    reason: str | None = None
    caller_name: str | None = None


@dataclass(slots=True, kw_only=True)
class CallReceived(BotEvent):
    """A phone call arrived. Usually the first event of a conversation.

    ``may_be_junk`` is true when the call looks like spam or an autodialer. ``transferred_from`` is set
    when another bot handed this caller over.
    """

    may_be_junk: bool = False
    sip_headers: dict[str, str] = field(default_factory=dict)
    transferred_from: BotTransferOrigin | None = None


@dataclass(slots=True, kw_only=True)
class OutboundCallStarted(BotEvent):
    """A call the bot placed to the user was answered; the phone channel is live."""

    __match_args__ = ("answerer",)

    answerer: Answerer = Answerer.UNKNOWN


@dataclass(slots=True, kw_only=True)
class SMSReceived(BotEvent):
    """A text message arrived that is not the answer to an open question."""

    __match_args__ = ("text",)

    text: str | None = None


@dataclass(slots=True, kw_only=True)
class MessageReceived(BotEvent):
    """The person wrote on a channel the bot was not asking anything on.

    The channel is now part of the conversation, so the bot can reply there.
    """

    __match_args__ = ("text",)

    text: str | None = None


@dataclass(slots=True, kw_only=True)
class Ready(BotEvent):
    """Everything you sent has finished and nothing is waiting on the person."""


@dataclass(slots=True, kw_only=True)
class Stalled(BotEvent):
    """A live phone call has nothing left to do.

    Reply with actions and the call continues; reply with none and BotRunner apologizes to the caller and
    hangs up.
    """

    idle_for_seconds: int = 0
    max_idle_seconds: int = 0


@dataclass(slots=True, kw_only=True)
class NoAudioDetected(BotEvent):
    """No audio was heard in the first seconds of the call; possibly an autodialer."""


@dataclass(slots=True, kw_only=True)
class SystemFailure(BotEvent):
    """BotRunner hit a failure and the conversation is about to end.

    Reply with a goodbye to have it played first; reply with nothing and the caller hears a stock apology.
    """

    __match_args__ = ("message",)

    message: str | None = None


@dataclass(slots=True, kw_only=True)
class ChannelClosed(BotEvent):
    """One channel of the conversation closed; others may still be open."""


@dataclass(slots=True, kw_only=True)
class ConversationEnded(BotEvent):
    """The conversation was brought to a close. Nothing more can be sent.

    ``by_user`` is true when the person ended it (hung up, closed the chat). When the conversation is
    parked, the same person can resume it until ``parked_until``. ``transferred_to`` is set when it ended
    because the caller was handed to this other bot.
    """

    by_user: bool = False
    parked_until: datetime | None = None
    transferred_to: UUID | None = None


@dataclass(slots=True, kw_only=True)
class ConversationAbandoned(BotEvent):
    """The person went quiet for too long and BotRunner closed the conversation."""

    last_interaction: datetime = NO_TIME
    idle_for_seconds: int = 0


@dataclass(slots=True, kw_only=True)
class ConversationResumed(BotEvent):
    """A parked conversation is live again: the same person got back in touch.

    Variables, tags and the transcript are intact. Nothing is asked yet, so respond as you would to a new
    call or message. ``text`` is what they sent; empty for a call.
    """

    text: str | None = None
    ended_at: datetime = NO_TIME
    parked_for_seconds: int = 0


@dataclass(slots=True, kw_only=True)
class UserDisconnected(BotEvent):
    """Web chat: the person's browser has been gone for a while.

    The conversation is still running; reply with nothing to wait for them, or end it.
    """

    disconnected_at: datetime = NO_TIME
    disconnected_for_seconds: int = 0


@dataclass(slots=True, kw_only=True)
class UserReconnected(BotEvent):
    """Web chat: the person came back after a :class:`UserDisconnected`."""

    disconnected_at: datetime = NO_TIME
    reconnected_at: datetime = NO_TIME
    disconnected_for_seconds: int = 0


@dataclass(slots=True, kw_only=True)
class MessageRecorded(BotEvent):
    """A voicemail finished recording while the caller was still on the line.

    ``transcript`` is what was said, as best it could be read; it may be empty.
    """

    voicemail_id: UUID = EMPTY_ID
    seconds: int = 0
    transcript: str | None = None


@dataclass(slots=True, kw_only=True)
class ConnectionMissed(BotEvent):
    """A call the bot placed did not connect. The original caller is still with the bot."""

    __match_args__ = ("reason",)

    reason: MissedReason = MissedReason.UNKNOWN


@dataclass(slots=True, kw_only=True)
class ConnectionMade(BotEvent):
    """A second party the bot dialed has answered. Bridge them with a Connect action."""

    __match_args__ = ("answerer",)

    answerer: Answerer = Answerer.UNKNOWN


@dataclass(slots=True, kw_only=True)
class ConnectionClosed(BotEvent):
    """One side of the conversation hung up while the conversation was kept alive."""


@dataclass(slots=True, kw_only=True)
class ConnectionsJoined(BotEvent):
    """The two connections are now bridged and can hear each other."""


@dataclass(slots=True, kw_only=True)
class ConnectCallFinished(BotEvent):
    """How a ConnectCall went.

    It is the only event the request produces, and it arrives once BotRunner has nothing left to do for
    it. ``connection_id`` is the connection of whoever answered when the outcome is ``CONNECTED``, and
    empty otherwise.
    """

    __match_args__ = ("outcome",)

    outcome: ConnectCallOutcome = ConnectCallOutcome.UNKNOWN


@dataclass(slots=True, kw_only=True)
class TransferStarted(BotEvent):
    """The caller is on their way to another bot.

    Nothing more can be said on this call; a :class:`ConversationEnded` follows.
    """

    application_id: UUID = EMPTY_ID
    bridged: bool = False


@dataclass(slots=True, kw_only=True)
class ListenerTriggered(BotEvent):
    """A background listener heard one of its triggers.

    ``keyword`` is the keyword that matched, for a keyword trigger, and ``key`` the key pressed, for a
    keypad trigger. ``text`` is what the person said around the trigger. ``interrupted_step`` is true
    when the step that was running was cut short for this.
    """

    listener_name: str | None = None
    trigger_name: str | None = None
    keyword: str | None = None
    key: str | None = None
    text: str | None = None
    interrupted_step: bool = False


@dataclass(slots=True, kw_only=True)
class ListenerStopped(BotEvent):
    """A background listener stopped on its own."""

    listener_name: str | None = None
    reason: str | None = None
    failed: bool = False


@dataclass(slots=True, kw_only=True)
class UtteranceTranslated(BotEvent):
    """One utterance relayed through live translation; sent only when you asked for them."""

    source_language: str | None = None
    target_language: str | None = None
    text: str | None = None
    translation: str | None = None


@dataclass(slots=True, kw_only=True)
class TranslationStopped(BotEvent):
    """Live translation stopped for the person on this connection.

    Both people still hear each other's own voice.
    """

    reason: str | None = None


# ---------------------------------------------------------------------------------------------------
# Queues


@dataclass(slots=True, kw_only=True)
class QueueEntered(BotEvent):
    """The caller is waiting in the queue. Start the hold audio.

    ``position`` is the place in line, starting at 1. ``estimated_wait_seconds`` is rounded up to the
    minute; 1200 means "more than 20 minutes". ``no_agents`` means nobody who serves the queue is on
    shift right now. ``callback_offered`` means the queue would rather call this person back; offer it
    with a RequestCallback action.
    """

    queue_id: UUID = EMPTY_ID
    entry_id: UUID = EMPTY_ID
    position: int = 0
    estimated_wait_seconds: int = 0
    no_agents: bool = False
    callback_offered: bool = False


@dataclass(slots=True, kw_only=True)
class QueueUpdate(BotEvent):
    """Where the caller stands in the queue now."""

    queue_id: UUID = EMPTY_ID
    position: int = 0
    estimated_wait_seconds: int = 0
    no_agents: bool = False
    callback_offered: bool = False


@dataclass(slots=True, kw_only=True)
class QueueCallbackScheduled(BotEvent):
    """The person will be called back and keeps their place in line.

    Unless ``offered_by_bot_runner`` is set, say goodbye and end the call; when it is set, BotRunner made
    the offer itself and is already saying goodbye, so send no actions. ``number`` is the number that
    will be rung.
    """

    queue_id: UUID = EMPTY_ID
    entry_id: UUID = EMPTY_ID
    number: str | None = None
    position: int = 0
    estimated_wait_seconds: int = 0
    offered_by_bot_runner: bool = False


@dataclass(slots=True, kw_only=True)
class QueueCallbackRefused(BotEvent):
    """The callback was not scheduled; the caller is still holding."""

    __match_args__ = ("reason",)

    queue_id: UUID = EMPTY_ID
    reason: QueueCallbackRefusal = QueueCallbackRefusal.UNKNOWN
    detail: str | None = None


@dataclass(slots=True, kw_only=True)
class QueueCallbackAnswered(BotEvent):
    """The person answered their callback and the conversation is live again.

    An agent is being found; :class:`QueueConnected` or :class:`QueueLeft` follows. ``attempt`` is which
    callback attempt reached them, starting at 1.
    """

    queue_id: UUID = EMPTY_ID
    entry_id: UUID = EMPTY_ID
    attempt: int = 0


@dataclass(slots=True, kw_only=True)
class QueueConnected(BotEvent):
    """An agent answered and is talking to the caller."""

    queue_id: UUID = EMPTY_ID
    agent_id: UUID = EMPTY_ID


@dataclass(slots=True, kw_only=True)
class QueueLeft(BotEvent):
    """The wait ended without an agent. The caller is still on the line."""

    __match_args__ = ("reason",)

    queue_id: UUID = EMPTY_ID
    reason: QueueLeftReason = QueueLeftReason.UNKNOWN
    detail: str | None = None


# ---------------------------------------------------------------------------------------------------
# Language understanding and language models


def _pairs_to_values(pairs: Any) -> dict[str, str]:
    values: dict[str, str] = {}
    for pair in pairs if isinstance(pairs, list) else []:
        if isinstance(pair, dict) and isinstance(pair.get("key"), str) and isinstance(pair.get("value"), str):
            values[pair["key"]] = pair["value"]
    return values


@dataclass(slots=True, kw_only=True)
class LLMOutcome:
    """How an LLM chat finished.

    ``code`` is one of the outcome codes you declared, or a failure. ``text`` is the text of a text
    outcome, or the reason for a failure. ``json`` is the JSON document of a JSON outcome. ``values`` are
    the named values of a values outcome; empty otherwise.
    """

    code: str | None = None
    text: str | None = wire("data", default=None)
    json: str | None = None
    values: dict[str, str] = wire("kvPs", default_factory=dict, read=_pairs_to_values)

    @property
    def is_failure(self) -> bool:
        """True when the model gave up or the chat could not be completed."""
        return self.code == LLM_FAILURE_CODE


@dataclass(slots=True, kw_only=True)
class LLMComplete(BotEvent):
    """An LLM chat or one-pass run finished; see ``outcome``."""

    __match_args__ = ("outcome",)

    chat_name: str | None = None
    outcome: LLMOutcome | None = None
    transcript: list[TranscriptLine] = field(default_factory=list)


@dataclass(slots=True, kw_only=True)
class ToolCall:
    """One function the model wants run. ``parameters`` are the values the model chose, by parameter name."""

    name: str | None = None
    parameters: dict[str, str] = field(default_factory=dict)


@dataclass(slots=True, kw_only=True)
class LLMToolCalls(BotEvent):
    """The model wants your functions run before it continues.

    Run them and answer with an LLMToolResults action naming the same chat; the chat is paused until you
    do.
    """

    __match_args__ = ("calls",)

    chat_name: str | None = None
    calls: list[ToolCall] = field(default_factory=list)


@dataclass(slots=True, kw_only=True)
class NLPAnalysisComplete(BotEvent):
    """The result of an NLPAnalysis action. Members you did not ask for are None.

    ``name`` is the name of the analysis this answers, ``reply`` the reply to the instructions you gave,
    and ``intent`` one of the intents you offered, or "none". ``entities`` are the extracted values by
    entity name; nested values are JSON text. ``error`` is set when the analysis could not run.
    """

    name: str | None = None
    judgment: str | None = None
    reply: str | None = wire("answer", default=None)
    intent: str | None = None
    entities: dict[str, str] = field(default_factory=dict)
    confidence: NLPConfidence | None = None
    error: str | None = None


# BotRunner's name for each event, in lower case because names are matched without regard to case.
_EVENT_TYPES: dict[str, type[BotEvent]] = {
    name.lower(): kind
    for name, kind in {
        "NumericAnswerReceived": NumericAnswerReceived,
        "StringAnswerReceived": StringAnswerReceived,
        "YesNoAnswerReceived": YesNoAnswerReceived,
        "DTMFAnswerReceived": DTMFAnswerReceived,
        "NLPAnswerReceived": NLPAnswerReceived,
        "UserNeedsTime": UserNeedsTime,
        "UserIsReady": UserIsReady,
        "UserWantsHelp": UserWantsHelp,
        "UserDoesntKnow": UserDoesntKnow,
        "InvalidAnswerReceived": InvalidAnswerReceived,
        "CallReceived": CallReceived,
        "OutboundCallStarted": OutboundCallStarted,
        "SMSReceived": SMSReceived,
        "MessageReceived": MessageReceived,
        "Ready": Ready,
        "Stalled": Stalled,
        "NoAudioDetected": NoAudioDetected,
        "SystemFailure": SystemFailure,
        "ChannelClosed": ChannelClosed,
        "ConversationEnded": ConversationEnded,
        "ConversationAbandoned": ConversationAbandoned,
        "ConversationResumed": ConversationResumed,
        "UserDisconnected": UserDisconnected,
        "UserReconnected": UserReconnected,
        "MessageRecorded": MessageRecorded,
        "ConnectionMissed": ConnectionMissed,
        "ConnectionMade": ConnectionMade,
        "ConnectionClosed": ConnectionClosed,
        "ConnectionsJoined": ConnectionsJoined,
        "ConnectCallFinished": ConnectCallFinished,
        "TransferStarted": TransferStarted,
        "ListenerTriggered": ListenerTriggered,
        "ListenerStopped": ListenerStopped,
        "UtteranceTranslated": UtteranceTranslated,
        "TranslationStopped": TranslationStopped,
        "QueueEntered": QueueEntered,
        "QueueUpdate": QueueUpdate,
        "QueueCallbackScheduled": QueueCallbackScheduled,
        "QueueCallbackRefused": QueueCallbackRefused,
        "QueueCallbackAnswered": QueueCallbackAnswered,
        "QueueConnected": QueueConnected,
        "QueueLeft": QueueLeft,
        "LLMComplete": LLMComplete,
        "LLMToolCalls": LLMToolCalls,
        "NLPAnalysisComplete": NLPAnalysisComplete,
    }.items()
}


def parse_event(data: Any) -> BotEvent:
    """Read an event from parsed JSON; a type this SDK does not know becomes an :class:`UnknownEvent`.

    Raises ValueError when a known event does not have the expected shape.
    """
    if not isinstance(data, dict):
        return UnknownEvent()

    name = next(
        (item for key, item in data.items() if key.lower() == "type" and isinstance(item, str)),
        None,
    )
    kind = _EVENT_TYPES.get(name.lower()) if name is not None else None
    if kind is not None:
        return from_wire(kind, data)

    # Only what every event has is read, so nothing else in an unknown event can make it unreadable.
    unknown = from_wire(UnknownEvent, {key: item for key, item in data.items() if key.lower() != "raw"})
    unknown.raw = data
    return unknown
