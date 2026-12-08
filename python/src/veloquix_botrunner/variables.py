"""The conversation's variables."""

from __future__ import annotations

import dataclasses
import json
from collections.abc import Iterator, Mapping, MutableMapping
from datetime import date, time
from decimal import Decimal
from enum import Enum
from typing import Any
from uuid import UUID


@dataclasses.dataclass(slots=True, kw_only=True)
class _Variable:
    """A variable as BotRunner sends and receives it."""

    value: str | None = None
    is_sensitive: bool = False
    available_to_agent: bool = False


class Variables(MutableMapping[str, str]):
    """The conversation's variables, as a mapping of names to text values.

    BotRunner keeps them for the life of the conversation and hands them back on every event. Read and
    write them freely; the SDK works out what changed and reports it with your response. Assigning None
    removes a variable.
    """

    def __init__(self, original: Mapping[str, _Variable] | None = None) -> None:
        self._original = {
            name: dataclasses.replace(variable)
            for name, variable in (original or {}).items()
            if variable.value is not None
        }
        self._current = {name: dataclasses.replace(variable) for name, variable in self._original.items()}

    def __getitem__(self, name: str) -> str:
        value = self._current[name].value
        assert value is not None
        return value

    def __setitem__(self, name: str, value: str | None) -> None:
        if value is None:
            self._current.pop(name, None)
        elif name in self._current:
            # Assigning a new value keeps the variable's flags.
            self._current[name].value = value
        else:
            self._current[name] = _Variable(value=value)

    def __delitem__(self, name: str) -> None:
        del self._current[name]

    def __iter__(self) -> Iterator[str]:
        return iter(self._current)

    def __len__(self) -> int:
        return len(self._current)

    def __repr__(self) -> str:
        return f"Variables({dict(self)!r})"

    def set(
        self, name: str, value: object, *, sensitive: bool = False, share_with_agent: bool = False
    ) -> None:
        """Set a value of any type, replacing the variable's flags; None removes the variable.

        Text is stored as it is, booleans and numbers as plain text (``true``, ``3``, ``1.5``), and
        anything else as JSON. A sensitive value is kept out of transcripts and logs; ``share_with_agent``
        shows it to a human agent the conversation is handed to (never when sensitive).
        """
        if value is None:
            self._current.pop(name, None)
            return

        self._current[name] = _Variable(
            value=_to_text(value), is_sensitive=sensitive, available_to_agent=share_with_agent
        )

    def get_int(self, name: str, default: int = 0) -> int:
        """Return a value as an integer, or ``default`` when it is not set or is not one."""
        try:
            return int(self._current[name].value or "")
        except (KeyError, ValueError):
            return default

    def get_float(self, name: str, default: float = 0.0) -> float:
        """Return a value as a float, or ``default`` when it is not set or is not a number."""
        try:
            return float(self._current[name].value or "")
        except (KeyError, ValueError):
            return default

    def get_bool(self, name: str, default: bool = False) -> bool:
        """Return a value as a boolean, or ``default`` when it is not set or is not ``true`` or ``false``."""
        text = (self.get(name) or "").strip().lower()
        if text == "true":
            return True
        if text == "false":
            return False
        return default

    def get_json(self, name: str, default: Any = None) -> Any:
        """Return a value parsed as JSON, or ``default`` when it is not set or is not JSON."""
        try:
            return json.loads(self._current[name].value or "")
        except (KeyError, ValueError):
            return default

    def is_sensitive(self, name: str) -> bool:
        """Return whether the variable is set and marked sensitive."""
        return name in self._current and self._current[name].is_sensitive

    def is_shared_with_agent(self, name: str) -> bool:
        """Return whether the variable is set and shown to a human agent on handoff."""
        return name in self._current and self._current[name].available_to_agent

    def _removed_names(self) -> list[str]:
        return [name for name in self._original if name not in self._current]

    def _changed(self) -> dict[str, _Variable]:
        return {
            name: dataclasses.replace(variable)
            for name, variable in self._current.items()
            if self._original.get(name) != variable
        }


def _to_text(value: object) -> str:
    if isinstance(value, str):
        return str(value)
    if isinstance(value, bool):
        return "true" if value else "false"
    if isinstance(value, float):
        # A whole number is written without a fraction, as BotRunner writes it.
        return str(int(value)) if value.is_integer() and abs(value) < 1e15 else repr(value)
    if isinstance(value, int | Decimal | UUID):
        return str(value)
    if isinstance(value, Enum):
        return value.name
    return json.dumps(value, default=_to_json, separators=(",", ":"))


def _to_json(value: object) -> Any:
    if dataclasses.is_dataclass(value) and not isinstance(value, type):
        return dataclasses.asdict(value)
    if isinstance(value, Enum):
        return value.name
    if isinstance(value, UUID | Decimal):
        return str(value)
    if isinstance(value, date | time):
        return value.isoformat()
    raise TypeError(f"{type(value).__name__} cannot be stored in a variable.")
