"""Who is on the other end of a web chat, email or text conversation."""

from __future__ import annotations

from . import _well_known
from .variables import Variables


class Sender:
    """Who is on the other end of a web chat, email or text conversation.

    It is refreshed from every message they send. The identity members (``id``, ``name``, ``email``,
    ``phone``, ``locale``, ``attribute()``) are only filled in when ``is_verified`` is true; everything
    else is supplied by the sender and proves nothing about who they are.
    """

    def __init__(self, variables: Variables) -> None:
        self._variables = variables

    @property
    def is_verified(self) -> bool:
        """True when the message carried an identity that was verified before it reached the bot."""
        return (self._variables.get(_well_known.USER_VERIFIED) or "").lower() == "true"

    @property
    def id(self) -> str | None:
        """The verified user's id."""
        return self._variables.get(_well_known.USER_ID)

    @property
    def name(self) -> str | None:
        """The verified user's name."""
        return self._variables.get(_well_known.USER_NAME)

    @property
    def email(self) -> str | None:
        """The verified user's email address."""
        return self._variables.get(_well_known.USER_EMAIL)

    @property
    def phone(self) -> str | None:
        """The verified user's phone number."""
        return self._variables.get(_well_known.USER_PHONE)

    @property
    def locale(self) -> str | None:
        """The verified user's locale."""
        return self._variables.get(_well_known.USER_LOCALE)

    def attribute(self, name: str) -> str | None:
        """Return one of the verified user's extra attributes, or None."""
        return self._variables.get(_well_known.USER_ATTRIBUTE_PREFIX + name)

    @property
    def channel(self) -> str | None:
        """How the message arrived, e.g. ``webchat``, ``email``, ``sms``."""
        return self._variables.get(_well_known.SENDER_CHANNEL)

    @property
    def address(self) -> str | None:
        """Where it came from: the email address, the phone number, or the web chat's id."""
        return self._variables.get(_well_known.SENDER_ADDRESS)

    @property
    def subject(self) -> str | None:
        """The email subject, when there is one."""
        return self._variables.get(_well_known.SENDER_SUBJECT)

    @property
    def code(self) -> str | None:
        """The code the person typed in before the chat opened, when the chat asked for one."""
        return self._variables.get(_well_known.SENDER_CODE)

    @property
    def page_url(self) -> str | None:
        """The page the web chat was opened on, without query string."""
        return self._variables.get(_well_known.PAGE_URL)

    @property
    def page_source(self) -> str | None:
        """The source of the page the web chat was opened on."""
        return self._variables.get(_well_known.PAGE_SOURCE)

    @property
    def page_path(self) -> str | None:
        """The path of the page the web chat was opened on."""
        return self._variables.get(_well_known.PAGE_PATH)
