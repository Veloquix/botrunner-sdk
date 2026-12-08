"""The bot's wording, by message key and language."""

from __future__ import annotations

from collections.abc import Mapping
from typing import Self


class MessageCatalog:
    """The bot's wording, by message key and language, so one bot can serve several languages.

    Fill it once at startup, optionally from a mapping of key to wording by language code, and read from
    it with ``Conversation.text``.
    """

    def __init__(self, messages: Mapping[str, Mapping[str, str]] | None = None) -> None:
        self._messages: dict[str, dict[str, str]] = {}
        for key, text_by_language in (messages or {}).items():
            self.add_all(key, text_by_language)

    def add(self, key: str, language_code: str, text: str) -> Self:
        """Add or replace the wording of one message in one language."""
        self._messages.setdefault(key, {})[language_code] = text
        return self

    def add_all(self, key: str, text_by_language: Mapping[str, str]) -> Self:
        """Add or replace one message in several languages at once, keyed by language code."""
        self._messages.setdefault(key, {}).update(text_by_language)
        return self

    def find(self, key: str, language_code: str) -> str | None:
        """Return the wording of a message in a language, or None when there is none."""
        return self._messages.get(key, {}).get(language_code)
