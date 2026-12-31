"""The actions a bot can ask BotRunner to run, and the parts they are built from."""

from __future__ import annotations

from dataclasses import dataclass, field
from datetime import date, time, timedelta
from typing import ClassVar, Self
from uuid import UUID

from ._well_known import AUDIO_FORMAT
from ._wire import EMPTY_ID, wire
from .enums import ChannelType, CloseStrategy, InputMode

_ONE_MILLISECOND = timedelta(milliseconds=1)
_ONE_SECOND = timedelta(seconds=1)


@dataclass(slots=True, kw_only=True)
class BotAction:
    """One thing for BotRunner to do. Actions run in the order you add them.

    Every action has a name; it comes back as ``Conversation.last_action`` so you know where the
    conversation is.
    """

    name: str


@dataclass(slots=True, kw_only=True)
class ConnectionAction(BotAction):
    """An action aimed at one connection. Leave ``connection_id`` empty for the primary connection."""

    connection_id: UUID = EMPTY_ID


# ---------------------------------------------------------------------------------------------------
# Speaking, playing and sending


@dataclass(slots=True, kw_only=True)
class Talk(ConnectionAction):
    """Says something to the person: spoken on a call, sent as a message elsewhere.

    ``message`` is the text shown in chat and recorded in the transcript; ``spoken_message`` is optional
    phone-only wording, for pronunciation hints or SSML. The language and channel default to the
    conversation's, ``voice`` to the default speech voice. ``record`` says whether the message is kept in
    the transcript.
    """

    _wire_type_: ClassVar[str] = "Talk"

    message: str | None = None
    spoken_message: str | None = None
    uses_ssml: bool = wire("usesSSML", default=False)
    language_code: str | None = None
    channel_type: ChannelType = ChannelType.UNKNOWN
    voice: str | None = None
    record: bool = wire("canRecord", default=True)


@dataclass(slots=True, kw_only=True)
class PlayAudio(ConnectionAction):
    """Plays audio on a call: raw 16-bit, 8 kHz, mono PCM, repeated ``repeat_count`` extra times."""

    _wire_type_: ClassVar[str] = "PlayAudio"

    audio: bytes | None = wire("audioAsBase64", default=None)
    _format: str = wire("format", default=AUDIO_FORMAT, init=False)
    repeat_count: int = 0
    channel_type: ChannelType = ChannelType.PHONE


@dataclass(slots=True, kw_only=True)
class SendDTMF(ConnectionAction):
    """Presses phone keys on the call, in order: 0-9, *, #, A-D."""

    _wire_type_: ClassVar[str] = "SendDTMF"

    keys: str | None = None


@dataclass(slots=True, kw_only=True)
class SendSMS(BotAction):
    """Sends a one-off text message that expects no reply.

    Leave ``to_number`` as None to text the person the bot is talking to.
    """

    _wire_type_: ClassVar[str] = "SendSMS"

    to_number: str | None = None
    message: str | None = None


@dataclass(slots=True, kw_only=True)
class ClearAudio(ConnectionAction):
    """Stops everything playing or pending on the connection, including an open question."""

    _wire_type_: ClassVar[str] = "ClearAudio"


@dataclass(slots=True, kw_only=True)
class CloseChannel(ConnectionAction):
    """Closes one channel of a connection and leaves the others open."""

    _wire_type_: ClassVar[str] = "CloseChannel"

    channel: ChannelType = ChannelType.UNKNOWN


@dataclass(slots=True, kw_only=True)
class EndConversation(ConnectionAction):
    """Ends the conversation. Nothing added after it will run."""

    _wire_type_: ClassVar[str] = "EndConversation"


@dataclass(slots=True, kw_only=True)
class RecordMessage(ConnectionAction):
    """Takes a voicemail. Say your own "leave a message" prompt first.

    Beeps, then records until the caller hangs up, goes quiet, presses a key or runs out of time.
    ``skill_id`` is the skill whose team receives the message; None leaves it for the whole account.
    ``language_code`` is the language the caller is expected to speak.
    """

    _wire_type_: ClassVar[str] = "RecordMessage"

    skill_id: UUID | None = None
    max_seconds: int = 120
    language_code: str | None = None


# ---------------------------------------------------------------------------------------------------
# Questions


@dataclass(slots=True, kw_only=True)
class AllowedInput:
    """One kind of answer a question accepts."""


@dataclass(slots=True, kw_only=True)
class NumericInput(AllowedInput):
    """Accepts a number, spoken or keyed.

    Lengths count digits, ``pattern`` is a regular expression the answer must match, and ``finish_key``
    is the phone key that ends keyed entry, e.g. "#".
    """

    _wire_type_: ClassVar[str] = "NumericInput"

    min_length: int | None = None
    max_length: int | None = None
    allow_decimal: bool = False
    pattern: str | None = wire("regexValidation", default=None)
    finish_key: str | None = wire("finishDTMFKey", default=None)
    mode: InputMode = wire("voiceAndDTMFUsage", default=InputMode.BOTH)


@dataclass(slots=True, kw_only=True)
class StringInput(AllowedInput):
    """Accepts free text.

    ``pattern`` is a regular expression the answer must match, and ``finish_key`` is the phone key that
    ends keyed entry, e.g. "#".
    """

    _wire_type_: ClassVar[str] = "StringInput"

    min_length: int | None = None
    max_length: int | None = None
    pattern: str | None = wire("regexValidation", default=None)
    finish_key: str | None = wire("finishDTMFKey", default=None)
    mode: InputMode = wire("voiceAndDTMFUsage", default=InputMode.BOTH)


@dataclass(slots=True, kw_only=True)
class YesNoInput(AllowedInput):
    """Accepts a yes or a no."""

    _wire_type_: ClassVar[str] = "YesNoInput"

    mode: InputMode = wire("voiceAndDTMFUsage", default=InputMode.BOTH)


@dataclass(slots=True)
class MenuOption:
    """A menu option: the phone key that selects it and the spoken words that also do."""

    key: str
    keywords: list[str] = field(default_factory=list)


@dataclass(slots=True, kw_only=True)
class DTMFInput(AllowedInput):
    """Accepts one option from a menu."""

    _wire_type_: ClassVar[str] = "DTMFInput"

    options: list[MenuOption] = wire("allowedEntries", default_factory=list)
    mode: InputMode = wire("voiceAndDTMFUsage", default=InputMode.BOTH)


@dataclass(slots=True, kw_only=True)
class OtherInputs(AllowedInput):
    """Lets the person ask for help, say they do not know, or ask for a moment instead of answering."""

    _wire_type_: ClassVar[str] = "OtherInputs"

    allow_dont_know: bool = wire("allowIDontKnow", default=False)
    allow_help: bool = False
    allow_wait: bool = False
    max_wait_in_minutes: int = 0
    on_wait_message: str | None = None
    on_wait_ended_message: str | None = None


@dataclass(slots=True)
class NLPIntent:
    """An intent the text can be classified into."""

    name: str
    description: str | None = None


@dataclass(slots=True)
class NLPEntity:
    """A value to pull out of the text.

    ``data_type`` is string, integer, number, boolean, or object. ``allowed_values`` restricts the value
    to one of these, and ``properties`` lists the nested members when the data type is object.
    """

    name: str
    description: str | None = None
    data_type: str = "string"
    required: bool = False
    allowed_values: list[str] | None = field(default=None, kw_only=True)
    properties: list[NLPEntity] | None = field(default=None, kw_only=True)


@dataclass(slots=True, kw_only=True)
class NLPInput(AllowedInput):
    """Has the answer interpreted: instructions to follow, intents to choose between, entities to extract."""

    _wire_type_: ClassVar[str] = "NLPInput"

    instructions: str | None = None
    intents: list[NLPIntent] = field(default_factory=list)
    entities: list[NLPEntity] = field(default_factory=list)


@dataclass(slots=True, kw_only=True)
class WebchatYesNoInput(AllowedInput):
    """Web chat: yes and no buttons."""

    _wire_type_: ClassVar[str] = "WebchatYesNoInput"

    yes_label: str = "Yes"
    no_label: str = "No"


@dataclass(slots=True)
class Choice:
    """One choice in a web chat list: the value you get back and what the person sees.

    The label defaults to the value.
    """

    value: str
    label: str | None = None

    def __post_init__(self) -> None:
        if self.label is None:
            self.label = self.value


@dataclass(slots=True, kw_only=True)
class WebchatSelectionInput(AllowedInput):
    """Web chat: a list of choices."""

    _wire_type_: ClassVar[str] = "WebchatSelectionInput"

    options: list[Choice] = field(default_factory=list)


@dataclass(slots=True, kw_only=True)
class WebchatDateInput(AllowedInput):
    """Web chat: a date picker."""

    _wire_type_: ClassVar[str] = "WebchatDateInput"

    minimum: date | None = None
    maximum: date | None = None


@dataclass(slots=True, kw_only=True)
class WebchatTimeInput(AllowedInput):
    """Web chat: a time picker."""

    _wire_type_: ClassVar[str] = "WebchatTimeInput"

    minimum: time | None = None
    maximum: time | None = None
    step_seconds: int = 60


@dataclass(slots=True, kw_only=True)
class WebchatEmailInput(AllowedInput):
    """Web chat: an email field."""

    _wire_type_: ClassVar[str] = "WebchatEmailInput"


@dataclass(slots=True, kw_only=True)
class WebchatPhoneNumberInput(AllowedInput):
    """Web chat: a phone number field."""

    _wire_type_: ClassVar[str] = "WebchatPhoneNumberInput"


@dataclass(slots=True, kw_only=True)
class WebchatCallInInput(AllowedInput):
    """Web chat: asks the person to phone in and keeps the chat open while they do.

    ``number_to_call`` defaults to the bot's own voice line; ``instructions`` are shown beside the number.
    """

    _wire_type_: ClassVar[str] = "WebchatCallInInput"

    number_to_call: str | None = None
    instructions: str | None = None


@dataclass(slots=True, kw_only=True)
class VoiceTimeouts:
    """Phone: how long to wait in silence for an answer, and how long a pause ends one, in milliseconds."""

    silence_milliseconds: int | None = wire("silenceTimeoutInMilliseconds", default=None)
    pause_milliseconds: int | None = wire("segmentationSilenceTimeoutInMilliseconds", default=None)


@dataclass(slots=True, kw_only=True)
class TextTimeouts:
    """Chat and text messages: how long to wait for an answer and for follow-up messages, in seconds."""

    silence_seconds: int | None = wire("silenceTimeoutInSeconds", default=None)
    pause_seconds: int | None = wire("segmentationSilenceInSeconds", default=None)


@dataclass(slots=True, kw_only=True)
class Question(ConnectionAction):
    """Asks the person something and waits for an answer.

    Chain the ``accept_…`` and ``show_…`` methods to say what a valid answer looks like; the answer
    arrives as the next event. Only one question can be open at a time, so make it the last action of
    the turn. The language and channel default to the conversation's.

    ``record_question`` and ``record_answer`` say whether each is kept in the transcript.
    ``process_on_hangup`` treats what was heard so far as the answer if the caller hangs up mid-answer,
    ``allow_interruption`` lets the person start answering before the question has finished playing, and
    ``allow_omnichannel`` lets them answer on a different channel than the one the question was asked on.
    """

    language_code: str | None = None
    channel_type: ChannelType = ChannelType.UNKNOWN
    voice_timeouts: VoiceTimeouts | None = wire("voiceChannelOverrides", default=None)
    sms_timeouts: TextTimeouts | None = wire("smsChannelOverrides", default=None)
    chat_timeouts: TextTimeouts | None = wire("chatChannelOverrides", default=None)
    record_question: bool = wire("canRecord", default=True)
    record_answer: bool = wire("canRecordResponse", default=True)
    process_on_hangup: bool = False
    allow_interruption: bool = True
    allow_omnichannel: bool = False
    allowed_inputs: list[AllowedInput] = field(default_factory=list)

    def accept_number(
        self,
        *,
        min_length: int | None = None,
        max_length: int | None = None,
        allow_decimal: bool = False,
        pattern: str | None = None,
        finish_key: str | None = None,
        mode: InputMode = InputMode.BOTH,
    ) -> Self:
        """Accept a number, spoken or keyed. Lengths count digits."""
        return self.accept(
            NumericInput(
                min_length=min_length,
                max_length=max_length,
                allow_decimal=allow_decimal,
                pattern=pattern,
                finish_key=finish_key,
                mode=mode,
            )
        )

    def accept_text(
        self,
        *,
        min_length: int | None = None,
        max_length: int | None = None,
        pattern: str | None = None,
        finish_key: str | None = None,
        mode: InputMode = InputMode.BOTH,
    ) -> Self:
        """Accept free text, optionally limited by length or a regular expression."""
        return self.accept(
            StringInput(
                min_length=min_length,
                max_length=max_length,
                pattern=pattern,
                finish_key=finish_key,
                mode=mode,
            )
        )

    def accept_yes_no(self, *, mode: InputMode = InputMode.BOTH) -> Self:
        """Accept a yes or a no."""
        return self.accept(YesNoInput(mode=mode))

    def accept_menu(self, *options: MenuOption) -> Self:
        """Accept one option from a menu; each option is a phone key plus the words that also select it."""
        return self.accept(DTMFInput(options=list(options)))

    def accept_natural_language(
        self,
        *,
        instructions: str | None = None,
        intents: list[NLPIntent] | None = None,
        entities: list[NLPEntity] | None = None,
    ) -> Self:
        """Have the answer interpreted for you; it arrives as an NLPAnswerReceived event.

        Give instructions to follow, intents to choose between, entities to extract, or any mix.
        """
        return self.accept(
            NLPInput(instructions=instructions, intents=list(intents or []), entities=list(entities or []))
        )

    def allow_help(self) -> Self:
        """Let the person ask for help; arrives as a UserWantsHelp event."""
        self._other().allow_help = True
        return self

    def allow_dont_know(self) -> Self:
        """Let the person say they do not know; arrives as a UserDoesntKnow event."""
        self._other().allow_dont_know = True
        return self

    def allow_wait(self, on_wait_message: str, on_wait_ended_message: str, *, max_minutes: int = 3) -> Self:
        """Let the person ask for a moment.

        BotRunner says ``on_wait_message``, waits up to ``max_minutes``, then says
        ``on_wait_ended_message``.
        """
        other = self._other()
        other.allow_wait = True
        other.on_wait_message = on_wait_message
        other.on_wait_ended_message = on_wait_ended_message
        other.max_wait_in_minutes = max_minutes
        return self

    def show_yes_no_buttons(self, *, yes_label: str = "Yes", no_label: str = "No") -> Self:
        """Web chat: show yes and no buttons."""
        return self.accept(WebchatYesNoInput(yes_label=yes_label, no_label=no_label))

    def show_choices(self, *choices: Choice) -> Self:
        """Web chat: show a list of choices; the answer's value is the chosen option's value."""
        return self.accept(WebchatSelectionInput(options=list(choices)))

    def show_date_picker(self, *, minimum: date | None = None, maximum: date | None = None) -> Self:
        """Web chat: show a date picker."""
        return self.accept(WebchatDateInput(minimum=minimum, maximum=maximum))

    def show_time_picker(
        self, *, minimum: time | None = None, maximum: time | None = None, step_seconds: int = 60
    ) -> Self:
        """Web chat: show a time picker."""
        return self.accept(WebchatTimeInput(minimum=minimum, maximum=maximum, step_seconds=step_seconds))

    def show_email_field(self) -> Self:
        """Web chat: show an email field."""
        return self.accept(WebchatEmailInput())

    def show_phone_number_field(self) -> Self:
        """Web chat: show a phone number field."""
        return self.accept(WebchatPhoneNumberInput())

    def show_call_in(self, *, number_to_call: str | None = None, instructions: str | None = None) -> Self:
        """Web chat: ask the person to phone in and keep the chat open while they do.

        Pair it with ``Conversation.expect_contacts`` so their call joins this conversation.
        """
        return self.accept(WebchatCallInInput(number_to_call=number_to_call, instructions=instructions))

    def accept(self, allowed_input: AllowedInput) -> Self:
        """Add an input you built yourself."""
        self.allowed_inputs.append(allowed_input)
        return self

    def with_voice_timeouts(
        self, *, silence: timedelta | None = None, pause: timedelta | None = None
    ) -> Self:
        """Phone: set how long to wait in silence for an answer, and how long a pause ends one.

        None keeps the default.
        """
        self.voice_timeouts = VoiceTimeouts(
            silence_milliseconds=_whole(silence, _ONE_MILLISECOND),
            pause_milliseconds=_whole(pause, _ONE_MILLISECOND),
        )
        return self

    def with_chat_timeouts(self, *, silence: timedelta | None = None, pause: timedelta | None = None) -> Self:
        """Web chat: set how long to wait for an answer and how long to keep collecting follow-up messages.

        A zero ``silence`` waits forever; follow-up messages within ``pause`` count as one answer. None
        keeps the default.
        """
        self.chat_timeouts = TextTimeouts(
            silence_seconds=_whole(silence, _ONE_SECOND), pause_seconds=_whole(pause, _ONE_SECOND)
        )
        return self

    def with_sms_timeouts(self, *, silence: timedelta | None = None, pause: timedelta | None = None) -> Self:
        """Text messages: the same as ``with_chat_timeouts``."""
        self.sms_timeouts = TextTimeouts(
            silence_seconds=_whole(silence, _ONE_SECOND), pause_seconds=_whole(pause, _ONE_SECOND)
        )
        return self

    def _other(self) -> OtherInputs:
        for allowed_input in self.allowed_inputs:
            if isinstance(allowed_input, OtherInputs):
                return allowed_input

        other = OtherInputs()
        self.allowed_inputs.append(other)
        return other


def _whole(duration: timedelta | None, unit: timedelta) -> int | None:
    return None if duration is None else duration // unit


@dataclass(slots=True, kw_only=True)
class AskQuestion(Question):
    """A question asked in words.

    ``message`` is the text shown in chat and recorded in the transcript; ``spoken_message`` is optional
    phone-only wording, for pronunciation hints or SSML. Set ``sensitive`` when the answer is expected to
    contain sensitive information.
    """

    _wire_type_: ClassVar[str] = "AskQuestion"

    message: str | None = None
    spoken_message: str | None = None
    uses_ssml: bool = wire("usesSSML", default=False)
    voice: str | None = None
    sensitive: bool = False


@dataclass(slots=True, kw_only=True)
class AudioOutput:
    """Audio to play: raw 16-bit, 8 kHz, mono PCM, repeated ``repeat_count`` extra times."""

    _wire_type_: ClassVar[str] = "AudioOutput"

    audio: bytes | None = wire("base64", default=None)
    _format: str = wire("format", default=AUDIO_FORMAT, init=False)
    repeat_count: int = 0


@dataclass(slots=True, kw_only=True)
class AskAudio(Question):
    """A question asked by playing audio you supply: raw 16-bit, 8 kHz, mono PCM."""

    _wire_type_: ClassVar[str] = "Ask"

    output: AudioOutput | None = None


# ---------------------------------------------------------------------------------------------------
# Language understanding and language models


@dataclass(slots=True, kw_only=True)
class NLPAnalysis(ConnectionAction):
    """Interprets text you already have, without saying anything.

    Follow instructions, pick an intent, extract entities, or any mix; the result arrives as an
    NLPAnalysisComplete event. ``instructions`` say what you want to learn about the text, in plain
    language. Set ``sensitive`` when the text may contain sensitive information.
    """

    _wire_type_: ClassVar[str] = "NLPAnalysis"

    text: str | None = None
    instructions: str | None = None
    intents: list[NLPIntent] = field(default_factory=list)
    entities: list[NLPEntity] = field(default_factory=list)
    sensitive: bool = False


@dataclass(slots=True)
class Field:
    """A named thing with a description the model reads."""

    name: str
    description: str | None = None


@dataclass(slots=True)
class TypedField(Field):
    """A :class:`Field` with a data type such as string, int or boolean."""

    data_type: str = "string"


@dataclass(slots=True, kw_only=True)
class Tool:
    """Something the model can use during a chat. The description tells it when."""

    name: str | None = None
    description: str | None = None


@dataclass(slots=True, kw_only=True)
class RequestInput(Tool):
    """Lets the model talk with the person. Without it the model can only use tools and finish."""

    _wire_type_: ClassVar[str] = "RequestInput"

    name: str | None = "RequestInput"
    description: str | None = "Ask the user a question and wait for their reply."


@dataclass(slots=True, kw_only=True)
class DocumentSearch(Tool):
    """Lets the model search a document collection. Set the collection name, search tags, or both."""

    _wire_type_: ClassVar[str] = "RAG"

    collection_name: str | None = None
    search_tags: list[str] | None = None


@dataclass(slots=True, kw_only=True)
class FunctionCall(Tool):
    """A function your bot implements.

    When the model calls it you receive an LLMToolCalls event with the parameters it chose; answer with
    :class:`LLMToolResults`.
    """

    _wire_type_: ClassVar[str] = "FunctionCall"

    parameters: list[TypedField] = field(default_factory=list)
    response_description: str | None = None
    response_values: list[TypedField] = field(default_factory=list)


@dataclass(slots=True, kw_only=True)
class OutcomeData:
    """The shape of the data an outcome returns."""


@dataclass(slots=True, kw_only=True)
class TextOutcomeData(OutcomeData):
    """A piece of text; ``how_to_populate`` tells the model what to put in it."""

    _wire_type_: ClassVar[str] = "StringOutcomeData"

    how_to_populate: str | None = None


@dataclass(slots=True, kw_only=True)
class ValuesOutcomeData(OutcomeData):
    """Named values."""

    _wire_type_: ClassVar[str] = "KVPsOutcomeData"

    values: list[Field] = wire("kvPs", default_factory=list)


@dataclass(slots=True, kw_only=True)
class JSONOutcomeData(OutcomeData):
    """A JSON document.

    ``schema`` is a full JSON schema for the response. Use it or ``properties``, not both.
    """

    _wire_type_: ClassVar[str] = "JSONOutcomeData"

    schema: str | None = None
    properties: list[TypedField] = field(default_factory=list)


@dataclass(slots=True, kw_only=True)
class ExpectedOutcome:
    """One way an LLM chat can finish.

    The code comes back on the LLMComplete event so you can branch on it.
    """

    code: str | None = None
    name: str | None = None
    description: str | None = None
    data: OutcomeData | None = None

    @classmethod
    def text(cls, code: str, name: str, description: str, how_to_populate: str | None = None) -> Self:
        """Build an outcome that returns a piece of text.

        ``how_to_populate`` tells the model what to put in it.
        """
        data = TextOutcomeData(how_to_populate=how_to_populate)
        return cls(code=code, name=name, description=description, data=data)

    @classmethod
    def values(cls, code: str, name: str, description: str, *values: Field) -> Self:
        """Build an outcome that returns named values."""
        return cls(code=code, name=name, description=description, data=ValuesOutcomeData(values=list(values)))

    @classmethod
    def json(
        cls, code: str, name: str, description: str, *properties: TypedField, schema: str | None = None
    ) -> Self:
        """Build an outcome that returns a JSON document.

        List the properties of the JSON object, or give a full JSON schema as ``schema`` instead.
        """
        data = JSONOutcomeData(schema=schema, properties=list(properties))
        return cls(code=code, name=name, description=description, data=data)


@dataclass(slots=True)
class Documentation:
    """Reference material for the model, written inline."""

    _wire_type_: ClassVar[str] = "Documentation"

    text: str | None = wire("rawText", default=None)


@dataclass(slots=True)
class DocumentationFile:
    """Reference material read from a file attached to the application.

    ``path`` is the file's path, as listed in ``Conversation.files``.
    """

    _wire_type_: ClassVar[str] = "DocumentationFile"

    path: str | None = None


@dataclass(slots=True, kw_only=True)
class Prompt:
    """What an LLM chat is for. You describe the job; BotRunner writes the actual prompt.

    ``topic`` is what the model is trying to get done for the person, ``role`` how it should behave while
    doing it, and ``documentation`` reference material it can draw on. ``outcomes`` are the ways the chat
    can finish; the model picks one and fills in its data. ``properties`` are facts about this
    conversation to hand to the model. Use :class:`PromptFile` to keep the description in a file attached
    to the application instead.
    """

    _wire_type_: ClassVar[str] = "SystemPrompt"

    topic: str | None = None
    role: str | None = None
    documentation: Documentation | DocumentationFile | None = None
    tools: list[Tool] = wire("allowedTools", default_factory=list)
    outcomes: list[ExpectedOutcome] = wire("expectedOutcomes", default_factory=list)
    properties: list[Field] = wire("providedProperties", default_factory=list)
    max_seconds: int = 35
    max_total_rounds: int = 12
    max_interactive_rounds: int = 5


@dataclass(slots=True, kw_only=True)
class PromptFile(Prompt):
    """A :class:`Prompt` kept in a JSON file attached to the application.

    ``path`` is the file's path, as listed in ``Conversation.files``. The file's contents replace every
    other property.
    """

    _wire_type_: ClassVar[str] = "SystemPromptFile"

    path: str | None = None


@dataclass(slots=True)
class Replacement:
    """A regular-expression substitution; matching is case-insensitive."""

    regex: str
    replacement: str


@dataclass(slots=True, kw_only=True)
class LLMChat(ConnectionAction):
    """Hands a stretch of the conversation to a language model.

    The model talks with the person, may call the tools in the prompt (LLMToolCalls events, answered with
    :class:`LLMToolResults`), and finishes with an LLMComplete event carrying one of the expected
    outcomes. Include a :class:`RequestInput` tool so the model can converse.

    ``chat_name`` identifies the chat in later events and defaults to the action name. The channel
    defaults to the one the conversation is happening on. ``initial_message`` is the person's words that
    start the chat, typically the answer that led you here, and ``max_rounds`` the most turns the model
    may take before the chat is failed. ``replacements`` are applied to everything the model says;
    ``spoken_replacements`` to speech only, never to chat text or the transcript. Set ``sensitive`` when
    the chat may involve sensitive information, and ``allow_omnichannel`` to let the person answer the
    model on a different channel.
    """

    _wire_type_: ClassVar[str] = "LLMHandling"

    chat_name: str = ""
    channel_type: ChannelType = ChannelType.UNKNOWN
    prompt: Prompt | None = wire("systemPrompt", default=None)
    initial_message: str | None = None
    max_rounds: int = 5
    sensitive: bool = False
    allow_omnichannel: bool = False
    replacements: list[Replacement] = wire("regexReplacements", default_factory=list)
    spoken_replacements: list[Replacement] = wire("spokenRegexReplacements", default_factory=list)
    voice: str = ""


@dataclass(slots=True, kw_only=True)
class LLMOnePass(ConnectionAction):
    """One input, one answer, no conversation: the model never speaks to the person.

    It may call tools and then returns one of the expected outcomes as an LLMComplete event. Good for a
    judgement call inside a scripted bot. ``chat_name`` identifies the run in later events and defaults
    to the action name, ``input`` is the text to process, and ``max_rounds`` the most tool rounds before
    the run is failed.
    """

    _wire_type_: ClassVar[str] = "LLMOnePass"

    chat_name: str = ""
    prompt: Prompt | None = wire("systemPrompt", default=None)
    input: str | None = None
    max_rounds: int = 3
    sensitive: bool = False


@dataclass(slots=True)
class ToolResult:
    """What one function returned, or why it could not run.

    ``values`` are the returned values, keyed by the response names the function declared.
    """

    name: str
    values: dict[str, str] = field(default_factory=dict)
    error: str | None = None

    @classmethod
    def failed(cls, name: str, error: str) -> Self:
        """Build a result reporting that the function could not run; the model is told."""
        return cls(name, error=error)


@dataclass(slots=True, kw_only=True)
class LLMToolResults(ConnectionAction):
    """Your answer to an LLMToolCalls event: one result per call. The chat then continues."""

    _wire_type_: ClassVar[str] = "LLMToolResults"

    chat_name: str | None = None
    results: list[ToolResult] = field(default_factory=list)


# ---------------------------------------------------------------------------------------------------
# Listening, dialing, bridging and queues


@dataclass(slots=True)
class Trigger:
    """What a background listener waits for."""

    name: str


@dataclass(slots=True)
class KeywordTrigger(Trigger):
    """Fires when any of the keywords is heard as a whole word or phrase."""

    _wire_type_: ClassVar[str] = "KeywordTrigger"

    keywords: list[str] = field(default_factory=list)


@dataclass(slots=True)
class KeyTrigger(Trigger):
    """Fires when the person presses the phone key."""

    _wire_type_: ClassVar[str] = "DTMFTrigger"

    key: str | None = None


@dataclass(slots=True, kw_only=True)
class BackgroundListener(ConnectionAction):
    """Listens in the background on a call while other things happen.

    Sends a ListenerTriggered event when a trigger matches. A listener lives until stopped, until it
    fires with ``stop_on_trigger`` set, or until the connection ends. ``language_code`` is the language
    of the speech to recognize and defaults to the conversation's language. ``interrupt_current_step``
    cuts short whatever is running on the connection when a trigger fires.
    """

    _wire_type_: ClassVar[str] = "BackgroundListener"

    language_code: str | None = None
    triggers: list[Trigger] = field(default_factory=list)
    stop_on_trigger: bool = wire("stopListeningOnTrigger", default=False)
    interrupt_current_step: bool = True


@dataclass(slots=True, kw_only=True)
class StopListener(ConnectionAction):
    """Stops one background listener by name, or all of them when no name is given."""

    _wire_type_: ClassVar[str] = "StopListener"

    listener_name: str = ""


@dataclass(slots=True, kw_only=True)
class DialConnection(BotAction):
    """Calls a second party while the original caller stays with the bot.

    A ConnectionMade or ConnectionMissed event follows; bridge the two with :class:`Connect`. ``to`` is
    the number to call. ``present_caller_number`` shows the original caller's number as the caller ID
    instead of the bot's. ``timeout_seconds`` is how long to ring; keep it short enough to stay out of
    voicemail. ``detect_answering_machine`` checks whether a person or a machine answered before
    reporting the call as made.
    """

    _wire_type_: ClassVar[str] = "DialConnection"

    to: str | None = None
    present_caller_number: bool = wire("asOtherConnection", default=False)
    timeout_seconds: int = wire("timeout", default=30)
    detect_answering_machine: bool = wire("useAMD", default=True)


@dataclass(slots=True, kw_only=True)
class DialSkill(BotAction):
    """Rings every available agent holding a skill and takes the first to answer.

    Name the skill by id or by name; the name is matched without regard to case and ignored when the id
    is set. A ConnectionMade or ConnectionMissed event follows, or the queue events when ``use_queue`` is
    set and the skill has a queue. ``present_caller_number`` shows the original caller's number to the
    agent instead of the bot's.
    """

    _wire_type_: ClassVar[str] = "DialSkill"

    skill_id: UUID = wire("skillIdentifier", default=EMPTY_ID)
    skill_name: str | None = None
    timeout_seconds: int = wire("timeout", default=30)
    present_caller_number: bool = wire("asOtherConnection", default=True)
    use_queue: bool = False


@dataclass(slots=True, kw_only=True)
class ConnectCall(BotAction):
    """Puts the caller through to someone in one request.

    BotRunner rings them, plays the caller a ring while it does, joins the two when someone answers, and
    sends a single ConnectCallFinished event saying how it went. No Ready, ConnectionMade or
    ConnectionsJoined event arrives while it runs, and once the two are joined either of them hanging up
    ends the conversation. Ring a skill by name or id, or one destination with ``to``.

    ``skill_name`` is the skill to ring, matched without regard to case and ignored when the id is set.
    ``to`` is one destination, when no skill is named: an agent (:meth:`agent`), one of the account's
    locations (:meth:`location`), or a phone number. An agent sees the caller's number; a location or a
    number sees the number the caller dialed. ``timeout_seconds`` is how long to ring; an agent's app can
    take 15 seconds to wake before it rings. ``polite_hangup`` is what to say to whoever answers after
    the caller has hung up. Left as None, a caller hanging up stops the ring. Set, the ring carries on:
    whoever answers hears this and is hung up on, and only then does ConnectCallFinished arrive, as
    ``CALLER_HUNG_UP``.
    """

    _wire_type_: ClassVar[str] = "ConnectCall"

    skill_name: str | None = None
    skill_id: UUID = wire("skillIdentifier", default=EMPTY_ID)
    to: str | None = None
    timeout_seconds: int = wire("timeout", default=30)
    polite_hangup: str | None = None

    @staticmethod
    def agent(agent_id: UUID) -> str:
        """Build the ``to`` that rings one agent's app, whatever their presence says."""
        return f"agent/{agent_id}"

    @staticmethod
    def location(location_id: UUID) -> str:
        """Build the ``to`` that calls one of the account's locations at its verified number."""
        return f"location/{location_id}"


@dataclass(slots=True, kw_only=True)
class OutboundDial(ConnectionAction):
    """Calls the person the bot is already talking to on another channel, such as from a web chat.

    An OutboundCallStarted or ConnectionMissed event follows. Outbound calling must be enabled for the
    application. ``to`` is the number to call and ``from_number`` the caller ID, one of the bot's own
    voice numbers; both in E.164 form.
    """

    _wire_type_: ClassVar[str] = "OutboundDial"

    to: str | None = None
    from_number: str | None = wire("from", default=None)
    timeout_seconds: int = wire("timeout", default=30)
    detect_answering_machine: bool = wire("useAMD", default=True)


@dataclass(slots=True, kw_only=True)
class ConversationStrategy:
    """How two bridged connections talk to each other."""


@dataclass(slots=True, kw_only=True)
class TransferStrategy(ConversationStrategy):
    """The two people hear each other directly."""

    _wire_type_: ClassVar[str] = "TransferConversationStrategy"


@dataclass(slots=True, kw_only=True)
class TranslationStrategy(ConversationStrategy):
    """Each person hears the other translated into their own language. Phone calls only.

    The original voice is kept quietly underneath. ``user_language`` is the caller's language and
    defaults to the conversation's; ``agent_language`` is the agent's and is required. ``user_voice`` and
    ``agent_voice`` are the voices that speak to each and default by language. ``original_voice_level``
    is how loud the original voice is under the translation, from 0 (muted) to 1. ``report_utterances``
    also sends an UtteranceTranslated event for every relayed utterance. ``max_words_per_batch``
    translates once this many words have been heard instead of waiting for a pause; zero waits. Set
    ``sensitive`` when the call may involve sensitive information.
    """

    _wire_type_: ClassVar[str] = "TranslationConversationStrategy"

    user_language: str | None = None
    agent_language: str | None = None
    user_voice: str | None = None
    agent_voice: str | None = None
    original_voice_level: float = 0.2
    report_utterances: bool = False
    max_words_per_batch: int = 14
    sensitive: bool = False


@dataclass(slots=True, kw_only=True)
class Connect(BotAction):
    """Bridges the conversation's two connections so the people on them can talk.

    A plain transfer by default; use a :class:`TranslationStrategy` for live translation.
    """

    _wire_type_: ClassVar[str] = "Connect"

    strategy: ConversationStrategy = wire("conversationStrategy", default_factory=TransferStrategy)
    on_hangup: CloseStrategy = wire("strategy", default=CloseStrategy.END_ON_HANGUP)


@dataclass(slots=True, kw_only=True)
class CloseConnection(ConnectionAction):
    """Hangs up one connection and keeps the conversation going on the other."""

    _wire_type_: ClassVar[str] = "CloseConnection"


@dataclass(slots=True, kw_only=True)
class TransferToBot(BotAction):
    """Hands the caller to another of your bots and ends this bot's part in the call. Phone calls only.

    A TransferStarted event follows, or ConnectionMissed when the other bot could not be reached.
    ``application_id`` is the application id of the bot to hand the caller to, and ``reason`` says why
    in a few words; the other bot sees it.
    """

    _wire_type_: ClassVar[str] = "TransferToBot"

    application_id: UUID = EMPTY_ID
    reason: str | None = None
    timeout_seconds: int = wire("timeout", default=20)


@dataclass(slots=True, kw_only=True)
class CallbackPrompts:
    """The wording of BotRunner's own callback offer. Members left as None keep the defaults.

    ``{minutes}`` is replaced with the estimated wait and ``{number}`` with the callback number.
    ``offer`` asks whether the caller would like a callback, ``confirm_number`` whether the number they
    are calling from is the right one, and ``enter_number`` which number to call back. ``scheduled`` is
    said before hanging up once the callback is scheduled, ``stay_on_the_line`` after a no or no usable
    answer, ``unavailable`` when a callback turns out not to be available, and ``connecting`` when the
    person answers the callback.
    """

    offer: str | None = None
    confirm_number: str | None = None
    enter_number: str | None = None
    scheduled: str | None = None
    stay_on_the_line: str | None = None
    unavailable: str | None = None
    connecting: str | None = None


@dataclass(slots=True, kw_only=True)
class EnterQueue(BotAction):
    """Puts the caller in a call queue and holds them there.

    QueueEntered follows straight away, QueueUpdate on your cadence, then QueueConnected when an agent
    answers or QueueLeft when the wait ends without one. Play hold audio or say something on each update.

    ``update_every_seconds`` is the time between QueueUpdate events; zero for none.
    ``give_up_when_nobody_on_shift_seconds`` leaves the queue once nobody has been on shift to serve it
    for that long. ``close_strategy`` is what happens when one side hangs up after the agent is
    connected. ``offer_callback`` lets BotRunner offer the caller a callback itself when the queue has
    one to offer, and handle the whole exchange; you then only hear about it through a
    QueueCallbackScheduled event. ``callback_prompts`` rewords that offer.
    """

    _wire_type_: ClassVar[str] = "EnterQueue"

    queue_id: UUID = EMPTY_ID
    update_every_seconds: int = 60
    give_up_when_nobody_on_shift_seconds: int = 60
    close_strategy: CloseStrategy = CloseStrategy.END_ON_HANGUP
    offer_callback: bool = False
    callback_prompts: CallbackPrompts | None = None


@dataclass(slots=True, kw_only=True)
class LeaveQueue(BotAction):
    """Takes the caller out of the queue they are waiting in; a QueueLeft event follows."""

    _wire_type_: ClassVar[str] = "LeaveQueue"


@dataclass(slots=True, kw_only=True)
class RequestCallback(BotAction):
    """Asks the queue to call the person back instead of holding. Only valid after the queue offered it.

    A QueueCallbackScheduled or QueueCallbackRefused event follows. ``number`` is the number to call
    back; None uses the number the caller is on.
    """

    _wire_type_: ClassVar[str] = "RequestCallback"

    number: str | None = None
