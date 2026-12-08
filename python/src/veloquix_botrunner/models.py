"""What a conversation knows about its connections, transcript and history."""

from __future__ import annotations

from dataclasses import dataclass, field
from datetime import datetime
from uuid import UUID

from ._wire import EMPTY_ID, NO_TIME
from .enums import ChannelType, Speaker


@dataclass(slots=True, kw_only=True)
class PhoneChannel:
    """The phone call on a connection. ``is_outbound`` is true when the bot placed the call."""

    user_number: str | None = None
    bot_number: str | None = None
    is_outbound: bool = False
    may_be_junk: bool = False
    channel_started: datetime = NO_TIME
    channel_ended: datetime | None = None


@dataclass(slots=True, kw_only=True)
class SmsChannel:
    """The text message exchange on a connection."""

    user_number: str | None = None
    bot_number: str | None = None
    is_outbound: bool = False
    channel_started: datetime = NO_TIME
    channel_ended: datetime | None = None


@dataclass(slots=True, kw_only=True)
class ChatChannel:
    """The web chat on a connection. ``origin`` is the site the chat was opened from."""

    origin: str | None = None
    channel_started: datetime = NO_TIME
    channel_ended: datetime | None = None


@dataclass(slots=True, kw_only=True)
class Channels:
    """The channels open on a connection; a channel that is not open is None."""

    phone: PhoneChannel | None = None
    sms: SmsChannel | None = None
    chat: ChatChannel | None = None


@dataclass(slots=True, kw_only=True)
class Connection:
    """One party in the conversation: the person who reached the bot, or someone the bot dialed."""

    id: UUID = EMPTY_ID
    channels: Channels = field(default_factory=Channels)


@dataclass(slots=True, kw_only=True)
class TranscriptLine:
    """One line of what has been said in the conversation.

    ``action`` is the name of the action that produced the line, ``parse_info`` is how BotRunner
    interpreted the line (when it did), and ``chat`` is the LLM chat the line belongs to, if any.
    """

    connection_id: UUID = EMPTY_ID
    channel_type: ChannelType = ChannelType.UNKNOWN
    action: str | None = None
    language_code: str | None = None
    text: str | None = None
    parse_info: str | None = None
    speaker: Speaker = Speaker.UNKNOWN
    timestamp: datetime = NO_TIME
    chat: str | None = None


@dataclass(slots=True, kw_only=True)
class KnownCustomer:
    """The customer on file. ``custom_identifier`` is your own identifier for this person, if you set one."""

    id: int = 0
    name: str | None = None
    custom_identifier: str | None = None
    phone_number: str | None = None
    email: str | None = None
    texting_allowed: bool = False


@dataclass(slots=True, kw_only=True)
class PastConversation:
    """An earlier, remembered conversation with the same person.

    ``application_id`` is which of the account's bots ran it, ``summary`` is a summary of what was said
    with sensitive values left out, and ``client_details`` holds the notes your bot stored in
    ``Conversation.customer_history_details`` that time.
    """

    conversation_id: UUID = EMPTY_ID
    application_id: UUID = EMPTY_ID
    channels: list[str] = field(default_factory=list)
    started: datetime = NO_TIME
    ended: datetime | None = None
    summary: str | None = None
    client_details: str | None = None


@dataclass(slots=True, kw_only=True)
class CustomerHistory:
    """What is known about the person from earlier conversations.

    Only present when the application remembers conversations. ``customer`` is the customer on file, or
    None when the contact is new; ``conversations`` are their most recent remembered conversations,
    newest first.
    """

    customer: KnownCustomer | None = None
    conversations: list[PastConversation] = field(default_factory=list)


@dataclass(frozen=True, slots=True, kw_only=True)
class BotFile:
    """A file attached to the application."""

    path: str
    content_type: str | None
    content: bytes

    def as_text(self) -> str:
        """Return the content decoded as UTF-8 text."""
        return self.content.decode("utf-8")
