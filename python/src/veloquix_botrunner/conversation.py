"""One turn of a conversation."""

from __future__ import annotations

import asyncio
import json
import urllib.error
import urllib.parse
import urllib.request
from collections.abc import Iterable, Sequence
from dataclasses import dataclass, field
from typing import Any, Self
from uuid import UUID

from . import _well_known
from ._secrets import open_secret
from ._wire import EMPTY_ID, from_wire, to_wire
from .actions import (
    AskAudio,
    AskQuestion,
    AudioOutput,
    BackgroundListener,
    BotAction,
    Connect,
    ConnectCall,
    DialConnection,
    DialSkill,
    EndConversation,
    EnterQueue,
    KeywordTrigger,
    LeaveQueue,
    LLMChat,
    LLMOnePass,
    LLMToolResults,
    NLPAnalysis,
    NLPEntity,
    NLPIntent,
    PlayAudio,
    Question,
    RecordMessage,
    RequestCallback,
    SendDTMF,
    SendSMS,
    StopListener,
    Talk,
    ToolResult,
    TransferToBot,
    TranslationStrategy,
)
from .enums import ChannelType, CloseStrategy
from .errors import BotRunnerError
from .events import BotEvent, parse_event
from .messages import MessageCatalog
from .models import BotFile, Channels, Connection, CustomerHistory, TranscriptLine
from .sender import Sender
from .tags import Tags
from .variables import Variables, _Variable

_RESOURCE_TIMEOUT_SECONDS = 30


@dataclass(slots=True, kw_only=True)
class _WebhookRequest:
    """The body of a webhook call from BotRunner."""

    conversation_id: UUID = EMPTY_ID
    connection_id: UUID = EMPTY_ID
    current_channels: Channels | None = None
    primary_connection: Connection | None = None
    secondary_connection: Connection | None = None
    variables: dict[str, _Variable] = field(default_factory=dict)
    transcript: list[TranscriptLine] = field(default_factory=list)
    is_active: bool = False
    tags: list[str] = field(default_factory=list)
    last_action: str | None = None
    state: Any = None
    bot_runner_url: str | None = None
    secret_names: list[str] = field(default_factory=list)
    secret_key: str | None = None
    files: list[str] = field(default_factory=list)
    customer_history: CustomerHistory | None = None


class Conversation:
    """One turn of a conversation.

    BotRunner calls your bot whenever something happens; this tells you what happened (``event``), what
    the conversation knows (``variables``, ``tags``, ``transcript``), and collects what you want done
    next (``say``, ``ask``, ``add`` and friends). Whatever you queue is sent when your handler returns.

    The SDK builds one for every webhook call; build your own with ``Conversation.from_json``.
    """

    def __init__(
        self,
        request: _WebhookRequest,
        *,
        account_id: str | None = None,
        application_id: str | None = None,
        messages: MessageCatalog | None = None,
    ) -> None:
        self._request = request
        self._event = parse_event(request.state)
        self._messages = messages or MessageCatalog()
        self._actions: list[BotAction] = []
        self._account_id = account_id
        self._application_id = application_id
        self._primary = request.primary_connection or Connection(
            id=request.connection_id, channels=request.current_channels or Channels()
        )
        self._variables = Variables(request.variables)
        self._tags = Tags(request.tags)
        self._sender = Sender(self._variables)
        self._channel = self._resolve_channel()

    @classmethod
    def from_json(
        cls,
        body: str | bytes,
        *,
        account_id: str | None = None,
        application_id: str | None = None,
        messages: MessageCatalog | None = None,
    ) -> Self:
        """Build a conversation from the JSON body of a webhook call, without checking where it came from.

        Meant for unit-testing your bot. Raises BotRunnerError when the body cannot be read.
        """
        try:
            data = json.loads(body)
            if data is None:
                raise BotRunnerError("The webhook request was empty.")
            request = from_wire(_WebhookRequest, data)
            return cls(request, account_id=account_id, application_id=application_id, messages=messages)
        except (ValueError, UnicodeDecodeError) as error:
            raise BotRunnerError("The webhook request could not be read.") from error

    @property
    def id(self) -> UUID:
        """The conversation's id."""
        return self._request.conversation_id

    @property
    def account_id(self) -> str | None:
        """The account the call is for."""
        return self._account_id

    @property
    def application_id(self) -> str | None:
        """The application the call is for."""
        return self._application_id

    @property
    def is_active(self) -> bool:
        """False once every channel has closed; nothing more can be said or asked."""
        return self._request.is_active

    @property
    def event(self) -> BotEvent:
        """What just happened. An event this SDK does not know is an UnknownEvent."""
        return self._event

    @property
    def last_action(self) -> str | None:
        """The name of the action the event relates to, or None at the start of a conversation."""
        return self._request.last_action

    @property
    def channel(self) -> ChannelType | None:
        """The channel the event happened on, and the default for what you say next.

        None when the conversation spans several channels and the event is not tied to one; name the
        channel yourself then.
        """
        return self._channel

    @property
    def primary(self) -> Connection:
        """The person who reached the bot (or whom the bot reached)."""
        return self._primary

    @property
    def secondary(self) -> Connection | None:
        """A second party the bot dialed, typically an agent; None until there is one."""
        return self._request.secondary_connection

    @property
    def user_number(self) -> str | None:
        """The person's phone number, from the call or text channel."""
        channels = self._primary.channels
        number = channels.phone.user_number if channels.phone else None
        return number or (channels.sms.user_number if channels.sms else None)

    @property
    def bot_number(self) -> str | None:
        """The bot's phone number the person called or texted."""
        channels = self._primary.channels
        number = channels.phone.bot_number if channels.phone else None
        return number or (channels.sms.bot_number if channels.sms else None)

    @property
    def variables(self) -> Variables:
        """The conversation's variables."""
        return self._variables

    @property
    def tags(self) -> Tags:
        """The conversation's tags."""
        return self._tags

    @property
    def sender(self) -> Sender:
        """Who is writing, for web chat, email and text conversations."""
        return self._sender

    @property
    def transcript(self) -> Sequence[TranscriptLine]:
        """Everything said so far, oldest first."""
        return self._request.transcript

    @property
    def customer_history(self) -> CustomerHistory | None:
        """What is known about the person from earlier conversations; None when nothing was looked up."""
        return self._request.customer_history

    @property
    def secret_names(self) -> Sequence[str]:
        """The names of the application's secrets; fetch values with ``get_secret``."""
        return self._request.secret_names

    @property
    def files(self) -> Sequence[str]:
        """The paths of the files attached to the application; fetch one with ``get_file``."""
        return self._request.files

    @property
    def actions(self) -> Sequence[BotAction]:
        """The actions queued so far this turn, in order."""
        return self._actions

    @property
    def language(self) -> str:
        """The language the bot speaks and listens in, as a code from ``Languages``.

        Starts as US English and stays set for the rest of the conversation.
        """
        return self._variables.get(_well_known.CURRENT_LANGUAGE, _well_known.DEFAULT_LANGUAGE)

    @language.setter
    def language(self, value: str) -> None:
        if not value or not value.strip():
            raise BotRunnerError("Language needs a language code such as en-US.")
        self._variables[_well_known.CURRENT_LANGUAGE] = value.strip()

    @property
    def failures(self) -> int:
        """A counter for your own retry logic, kept across turns. Starts at zero."""
        return self._variables.get_int(_well_known.FAILURE_COUNT)

    @failures.setter
    def failures(self, value: int) -> None:
        self._variables[_well_known.FAILURE_COUNT] = str(value)

    @property
    def time_zone(self) -> str | None:
        """The IANA time zone the bot works in, e.g. ``America/Chicago``.

        LLM chats are told the current date and time in it. None when unset, which means US Central.
        """
        return (self._variables.get(_well_known.TIME_ZONE) or "").strip() or None

    @time_zone.setter
    def time_zone(self, value: str | None) -> None:
        self._variables[_well_known.TIME_ZONE] = (value or "").strip() or None

    @property
    def save_customer_history(self) -> bool:
        """Whether this conversation is remembered for the next time the person gets in touch."""
        return self._variables.get_bool(_well_known.SAVE_CUSTOMER_HISTORY)

    @save_customer_history.setter
    def save_customer_history(self, value: bool) -> None:
        self._variables[_well_known.SAVE_CUSTOMER_HISTORY] = "true" if value else "false"

    @property
    def customer_history_details(self) -> str | None:
        """Your own notes to store with the remembered conversation."""
        return self._variables.get(_well_known.CUSTOMER_HISTORY_DETAILS)

    @customer_history_details.setter
    def customer_history_details(self, value: str | None) -> None:
        self._variables[_well_known.CUSTOMER_HISTORY_DETAILS] = value

    @property
    def park_conversation(self) -> bool:
        """Whether the conversation stays reachable for a while after it ends.

        While it does, the person can pick it back up by text, chat or email.
        """
        return self._variables.get_bool(_well_known.PARK_CONVERSATION)

    @park_conversation.setter
    def park_conversation(self, value: bool) -> None:
        self._variables[_well_known.PARK_CONVERSATION] = "true" if value else "false"

    @property
    def parking_minutes(self) -> int | None:
        """How many minutes a parked conversation stays reachable; None means the default of 15."""
        minutes = self._variables.get_int(_well_known.PARKING_MINUTES)
        return minutes if minutes > 0 else None

    @parking_minutes.setter
    def parking_minutes(self, value: int | None) -> None:
        self._variables[_well_known.PARKING_MINUTES] = str(value) if value is not None and value > 0 else None

    def expect_contacts(self, *contacts: str) -> None:
        """Tell BotRunner how else this person may get in touch.

        Each contact is a phone number, an email address, or a code they will type into a web chat
        (``code:123456``). Anything arriving from one of them joins this conversation instead of starting
        a new one.
        """
        known = (self._variables.get(_well_known.EXPECTED_CONTACTS) or "").split(",")
        merged: dict[str, str] = {}
        for contact in (*known, *contacts):
            trimmed = (contact or "").strip()
            if trimmed:
                merged.setdefault(trimmed.lower(), trimmed)

        if merged:
            self._variables[_well_known.EXPECTED_CONTACTS] = ",".join(merged.values())

    def text(self, key: str) -> str:
        """Return the wording of a message from the catalog in the conversation's language.

        Raises BotRunnerError when the catalog has no such message in that language.
        """
        wording = self._messages.find(key, self.language)
        if wording is None:
            raise BotRunnerError(f"There is no message '{key}' for language {self.language}.")
        return wording

    def say(
        self,
        name: str,
        message: str,
        *,
        spoken_message: str | None = None,
        channel: ChannelType | None = None,
        language: str | None = None,
        voice: str | None = None,
        uses_ssml: bool = False,
        connection_id: UUID | None = None,
    ) -> Self:
        """Say something.

        ``spoken_message`` is optional phone-only wording (pronunciation hints or SSML); the channel and
        language default to the conversation's.
        """
        return self.add(
            Talk(
                name=name,
                message=message,
                spoken_message=spoken_message,
                channel_type=channel or ChannelType.UNKNOWN,
                language_code=language,
                voice=voice,
                uses_ssml=uses_ssml,
                connection_id=connection_id or EMPTY_ID,
            )
        )

    def ask(
        self,
        name: str,
        message: str,
        *,
        spoken_message: str | None = None,
        channel: ChannelType | None = None,
        language: str | None = None,
        voice: str | None = None,
        uses_ssml: bool = False,
        connection_id: UUID | None = None,
    ) -> Question:
        """Ask a question and return it so you can chain what answers it accepts.

        For example ``conversation.ask("age", "How old are you?").accept_number()``. The answer arrives as
        the next event.
        """
        question = AskQuestion(
            name=name,
            message=message,
            spoken_message=spoken_message,
            channel_type=channel or ChannelType.UNKNOWN,
            language_code=language,
            voice=voice,
            uses_ssml=uses_ssml,
            connection_id=connection_id or EMPTY_ID,
        )
        self.add(question)
        return question

    def ask_with_audio(
        self,
        name: str,
        audio: bytes,
        *,
        repeat_count: int = 0,
        language: str | None = None,
        connection_id: UUID | None = None,
    ) -> Question:
        """Ask a question by playing your own audio (raw 16-bit, 8 kHz, mono PCM) instead of speaking text."""
        question = AskAudio(
            name=name,
            output=AudioOutput(audio=audio, repeat_count=repeat_count),
            channel_type=ChannelType.PHONE,
            language_code=language,
            connection_id=connection_id or EMPTY_ID,
        )
        self.add(question)
        return question

    def play_audio(
        self, name: str, audio: bytes, *, repeat_count: int = 0, connection_id: UUID | None = None
    ) -> Self:
        """Play audio on the call: raw 16-bit, 8 kHz, mono PCM, repeated ``repeat_count`` extra times."""
        return self.add(
            PlayAudio(
                name=name, audio=audio, repeat_count=repeat_count, connection_id=connection_id or EMPTY_ID
            )
        )

    def send_dtmf(self, name: str, keys: str, *, connection_id: UUID | None = None) -> Self:
        """Press phone keys on the call, e.g. to get through another system's menu."""
        return self.add(SendDTMF(name=name, keys=keys, connection_id=connection_id or EMPTY_ID))

    def send_sms(self, name: str, message: str, *, to_number: str | None = None) -> Self:
        """Send a one-off text message, to the person the bot is talking to unless a number is given."""
        return self.add(SendSMS(name=name, message=message, to_number=to_number))

    def analyze(
        self,
        name: str,
        text: str,
        *,
        instructions: str | None = None,
        intents: Iterable[NLPIntent] | None = None,
        entities: Iterable[NLPEntity] | None = None,
        sensitive: bool = False,
    ) -> Self:
        """Interpret text you already have without saying anything.

        The result arrives as an NLPAnalysisComplete event. Give instructions, intents, entities, or any
        mix.
        """
        return self.add(
            NLPAnalysis(
                name=name,
                text=text,
                instructions=instructions,
                intents=list(intents or []),
                entities=list(entities or []),
                sensitive=sensitive,
            )
        )

    def answer_tool_calls(self, name: str, chat_name: str, *results: ToolResult) -> Self:
        """Answer an LLMToolCalls event with the results of the functions the model asked for."""
        return self.add(LLMToolResults(name=name, chat_name=chat_name, results=list(results)))

    def listen(
        self,
        name: str,
        keywords: Iterable[str],
        *,
        stop_on_trigger: bool = False,
        interrupt_current_step: bool = True,
        language: str | None = None,
        connection_id: UUID | None = None,
    ) -> Self:
        """Start listening in the background of a call for any of the keywords.

        A ListenerTriggered event arrives when one is heard. The action name doubles as the listener's
        name.
        """
        return self.add(
            BackgroundListener(
                name=name,
                triggers=[KeywordTrigger(name, list(keywords))],
                stop_on_trigger=stop_on_trigger,
                interrupt_current_step=interrupt_current_step,
                language_code=language,
                connection_id=connection_id or EMPTY_ID,
            )
        )

    def stop_listening(
        self, name: str, *, listener_name: str | None = None, connection_id: UUID | None = None
    ) -> Self:
        """Stop the named background listener, or every listener when no name is given."""
        return self.add(
            StopListener(
                name=name, listener_name=listener_name or "", connection_id=connection_id or EMPTY_ID
            )
        )

    def dial(
        self,
        name: str,
        to: str,
        *,
        timeout_seconds: int = 30,
        present_caller_number: bool = False,
        detect_answering_machine: bool = True,
    ) -> Self:
        """Call a second party while the caller stays with the bot.

        A ConnectionMade or ConnectionMissed event follows; bridge the two with ``connect``.
        """
        return self.add(
            DialConnection(
                name=name,
                to=to,
                timeout_seconds=timeout_seconds,
                present_caller_number=present_caller_number,
                detect_answering_machine=detect_answering_machine,
            )
        )

    def dial_skill(
        self, name: str, skill_name: str, *, timeout_seconds: int = 30, use_queue: bool = False
    ) -> Self:
        """Ring every available agent holding the named skill and take the first to answer."""
        return self.add(
            DialSkill(name=name, skill_name=skill_name, timeout_seconds=timeout_seconds, use_queue=use_queue)
        )

    def connect_call_to_skill(
        self, name: str, skill_name: str, *, polite_hangup: str | None = None, timeout_seconds: int = 30
    ) -> Self:
        """Put the caller through to whoever answers the named skill's ring, in one request.

        A single ConnectCallFinished event follows, saying how it went. ``polite_hangup`` is said to
        whoever answers once the caller has hung up; left as None, the ring stops instead.
        """
        return self.add(
            ConnectCall(
                name=name,
                skill_name=skill_name,
                polite_hangup=polite_hangup,
                timeout_seconds=timeout_seconds,
            )
        )

    def connect_call(
        self, name: str, to: str, *, polite_hangup: str | None = None, timeout_seconds: int = 30
    ) -> Self:
        """Put the caller through to one destination, in one request.

        ``to`` is ``ConnectCall.agent(...)``, ``ConnectCall.location(...)``, or a phone number. A single
        ConnectCallFinished event follows, saying how it went. ``polite_hangup`` is said to whoever
        answers once the caller has hung up; left as None, the ring stops instead.
        """
        return self.add(
            ConnectCall(name=name, to=to, polite_hangup=polite_hangup, timeout_seconds=timeout_seconds)
        )

    def connect(self, name: str, *, on_hangup: CloseStrategy = CloseStrategy.END_ON_HANGUP) -> Self:
        """Bridge the caller and the party the bot dialed so they can talk."""
        return self.add(Connect(name=name, on_hangup=on_hangup))

    def connect_with_translation(
        self,
        name: str,
        agent_language: str,
        *,
        user_language: str | None = None,
        on_hangup: CloseStrategy = CloseStrategy.END_ON_HANGUP,
    ) -> Self:
        """Bridge the two parties with live translation.

        Translates between the caller's language (the conversation's, unless given) and the agent's.
        """
        strategy = TranslationStrategy(agent_language=agent_language, user_language=user_language)
        return self.add(Connect(name=name, on_hangup=on_hangup, strategy=strategy))

    def enter_queue(
        self, name: str, queue_id: UUID, *, update_every_seconds: int = 60, offer_callback: bool = False
    ) -> Self:
        """Put the caller in a call queue. Queue events follow.

        Set ``offer_callback`` to let BotRunner offer a callback itself when the queue has one to offer.
        """
        return self.add(
            EnterQueue(
                name=name,
                queue_id=queue_id,
                update_every_seconds=update_every_seconds,
                offer_callback=offer_callback,
            )
        )

    def leave_queue(self, name: str) -> Self:
        """Take the caller out of the queue they are waiting in."""
        return self.add(LeaveQueue(name=name))

    def request_callback(self, name: str, *, number: str | None = None) -> Self:
        """Ask the queue to call the person back, on the number they are calling from unless one is given."""
        return self.add(RequestCallback(name=name, number=number))

    def transfer_to_bot(
        self, name: str, application_id: UUID, *, reason: str | None = None, timeout_seconds: int = 20
    ) -> Self:
        """Hand the caller to another of your bots; ``reason`` is passed along to it."""
        return self.add(
            TransferToBot(
                name=name, application_id=application_id, reason=reason, timeout_seconds=timeout_seconds
            )
        )

    def record_message(self, name: str, *, skill_id: UUID | None = None, max_seconds: int = 120) -> Self:
        """Take a voicemail, starting at the beep. Say your own prompt first."""
        return self.add(
            RecordMessage(name=name, skill_id=skill_id, max_seconds=max_seconds, language_code=self.language)
        )

    def end(self, name: str) -> Self:
        """End the conversation once everything queued before it has finished."""
        return self.add(EndConversation(name=name))

    def add(self, action: BotAction) -> Self:
        """Queue any action.

        Use this for the ones without a shortcut method, such as an ``LLMChat``. A missing language or
        channel is filled in from the conversation.
        """
        match action:
            case Talk():
                if action.language_code is None:
                    action.language_code = self.language
                action.channel_type = self._or_default(action.channel_type)
            case Question():
                if action.language_code is None:
                    action.language_code = self.language
                action.channel_type = self._or_default(action.channel_type)
                if action.connection_id == EMPTY_ID:
                    self._require_open_channel(action.channel_type)
            case LLMChat():
                action.channel_type = self._or_default(action.channel_type)
            case BackgroundListener(language_code=None):
                action.language_code = self.language
            case Connect(strategy=TranslationStrategy(user_language=None) as translation):
                translation.user_language = self.language

        self._actions.append(action)
        return self

    def get_secret(self, application_token: str, name: str) -> str:
        """Return the value of one of the application's secrets. Pass your bot's own application token.

        This makes a blocking network call; use ``aget_secret`` from async code.
        """
        secrets = self.get_secrets(application_token, [name])
        if name not in secrets:
            raise BotRunnerError(f"BotRunner did not return the secret '{name}'.")
        return secrets[name]

    def get_secrets(self, application_token: str, names: Iterable[str]) -> dict[str, str]:
        """Return the values of several of the application's secrets, by name.

        Every name must be one of ``secret_names``. Pass your bot's own application token. This makes a
        blocking network call; use ``aget_secrets`` from async code.
        """
        body = json.dumps({"names": list(dict.fromkeys(names))}).encode("utf-8")
        content, _ = self._fetch("secrets", f"v1/conversations/{self.id}/secrets", application_token, body)

        try:
            sealed = json.loads(content).get("secrets") or {}
        except (ValueError, AttributeError) as error:
            raise BotRunnerError("BotRunner's answer for secrets could not be read.") from error
        return {name: open_secret(self._request.secret_key, name, value) for name, value in sealed.items()}

    def get_file(self, application_token: str, path: str) -> BotFile:
        """Return one of the files attached to the application.

        The path must be one of ``files``. Pass your bot's own application token. This makes a blocking
        network call; use ``aget_file`` from async code.
        """
        escaped = "/".join(urllib.parse.quote(segment, safe="") for segment in path.strip("/").split("/"))
        content, content_type = self._fetch(
            f"file '{path}'", f"v1/conversations/{self.id}/files/{escaped}", application_token
        )
        return BotFile(path=path, content_type=content_type, content=content)

    async def aget_secret(self, application_token: str, name: str) -> str:
        """Return the value of one of the application's secrets without blocking the event loop."""
        return await asyncio.to_thread(self.get_secret, application_token, name)

    async def aget_secrets(self, application_token: str, names: Iterable[str]) -> dict[str, str]:
        """Return the values of several of the application's secrets without blocking the event loop."""
        return await asyncio.to_thread(self.get_secrets, application_token, list(names))

    async def aget_file(self, application_token: str, path: str) -> BotFile:
        """Return one of the files attached to the application without blocking the event loop."""
        return await asyncio.to_thread(self.get_file, application_token, path)

    def to_response(self) -> dict[str, Any]:
        """Return the answer to the webhook call as JSON-ready data.

        Holds the queued actions plus what changed in the variables and tags. Raises BotRunnerError when
        a queued action is missing something it needs.
        """
        for action in self._actions:
            _check(action)

        updates: list[dict[str, Any]] = []
        if removed_variables := self._variables._removed_names():
            updates.append({"type": "RemoveVariables", "names": removed_variables})
        if changed_variables := self._variables._changed():
            updates.append({"type": "SetVariables", "variables": to_wire(changed_variables)})
        if added_tags := self._tags._added():
            updates.append({"type": "AddTags", "tags": added_tags})
        if removed_tags := self._tags._removed():
            updates.append({"type": "RemoveTags", "tags": removed_tags})

        return {"conversationId": str(self.id), "actions": to_wire(self._actions), "dataUpdates": updates}

    def to_response_json(self) -> str:
        """Return the JSON body that answers the webhook call; see ``to_response``."""
        return json.dumps(self.to_response(), separators=(",", ":"))

    def _resolve_channel(self) -> ChannelType | None:
        if self._event.channel is not None:
            return self._event.channel

        channels = self._primary.channels
        if channels.phone is not None and channels.sms is None:
            return ChannelType.PHONE
        if channels.sms is not None and channels.phone is None:
            return ChannelType.SMS
        return ChannelType.CHAT if channels.chat is not None else None

    def _or_default(self, channel: ChannelType) -> ChannelType:
        return channel if channel != ChannelType.UNKNOWN else self._channel or ChannelType.UNKNOWN

    def _require_open_channel(self, channel: ChannelType) -> None:
        # A text needs no open channel: asking by SMS starts one. A call or a web chat has to exist already.
        channels = self._primary.channels
        if channel == ChannelType.PHONE and self._channel != ChannelType.PHONE and channels.phone is None:
            raise BotRunnerError("There is no phone call on this conversation to ask on.")
        if channel == ChannelType.CHAT and self._channel != ChannelType.CHAT and channels.chat is None:
            raise BotRunnerError("There is no web chat on this conversation; only the person can open one.")

    def _fetch(
        self, what: str, relative: str, application_token: str, body: bytes | None = None
    ) -> tuple[bytes, str | None]:
        base = (self._request.bot_runner_url or "").strip()
        if not base:
            raise BotRunnerError("Secrets and files are not available for this conversation.")
        if urllib.parse.urlsplit(base).scheme not in ("http", "https"):
            raise BotRunnerError("Secrets and files are not available for this conversation.")

        request = urllib.request.Request(
            f"{base.rstrip('/')}/{relative}",
            data=body,
            method="GET" if body is None else "POST",
            headers={"Authorization": f"Bearer {application_token}"},
        )
        if body is not None:
            request.add_header("Content-Type", "application/json; charset=utf-8")

        try:
            with urllib.request.urlopen(request, timeout=_RESOURCE_TIMEOUT_SECONDS) as response:
                return response.read(), response.headers.get("Content-Type")
        except urllib.error.HTTPError as error:
            detail = error.read().decode("utf-8", errors="replace")
            raise BotRunnerError(
                f"BotRunner refused {what}: {error.code} {error.reason}. {detail}".rstrip()
            ) from error
        except OSError as error:
            raise BotRunnerError(f"BotRunner could not be reached for {what}: {error}") from error


def _check(action: BotAction) -> None:
    missing: str | None = None
    match action:
        case Talk(message=None) | AskQuestion(message=None):
            missing = "a message"
        case AskAudio(output=None) | PlayAudio(audio=None | b""):
            missing = "audio"
        case AskAudio(output=AudioOutput(audio=None | b"")):
            missing = "audio"
        case SendDTMF(keys=None | ""):
            missing = "keys"
        case NLPAnalysis(text=None):
            missing = "text"
        case LLMChat(prompt=None) | LLMOnePass(prompt=None):
            missing = "a prompt"
        case LLMOnePass(input=None):
            missing = "input"
        case LLMToolResults(chat_name=None | ""):
            missing = "a chat name"

    if missing is not None:
        raise BotRunnerError(f"The {type(action).__name__} action '{action.name}' needs {missing}.")
