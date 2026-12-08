"""Reads and writes the JSON exchanged with BotRunner.

A dataclass field is written under its name in camelCase unless it is declared with :func:`wire`, which
names the JSON property explicitly. A class that sets ``_wire_type_`` is written with that value as its
``"type"`` discriminator.
"""

from __future__ import annotations

import base64
import dataclasses
from collections.abc import Callable, Mapping
from datetime import UTC, date, datetime, time
from decimal import Decimal
from enum import Enum, StrEnum
from functools import cache
from types import NoneType, UnionType
from typing import Any, Self, TypeVar, Union, get_args, get_origin, get_type_hints
from uuid import UUID

T = TypeVar("T")

EMPTY_ID = UUID(int=0)
"""The id that stands for "none": on an action it means the primary connection."""

NO_TIME = datetime.min.replace(tzinfo=UTC)
"""The value of a timestamp BotRunner did not send."""


class WireEnum(StrEnum):
    """A string enum that is read without regard to case and never fails on a name it does not know."""

    @classmethod
    def _missing_(cls, value: object) -> Self:
        members = list(cls)
        if isinstance(value, str):
            wanted = value.lower()
            for member in members:
                if wanted in (member.value.lower(), member.name.lower().replace("_", "")):
                    return member
        elif isinstance(value, int) and not isinstance(value, bool) and 0 <= value < len(members):
            return members[value]
        return next((member for member in members if member.name == "UNKNOWN"), members[0])


def wire(
    name: str,
    *,
    default: Any = dataclasses.MISSING,
    default_factory: Any = dataclasses.MISSING,
    read: Callable[[Any], Any] | None = None,
    init: bool = True,
) -> Any:
    """Declare a dataclass field whose JSON property is ``name``; ``read`` converts the incoming value."""
    return dataclasses.field(
        default=default,
        default_factory=default_factory,
        init=init,
        repr=init,
        metadata={"wire": name, "read": read},
    )


def to_wire(value: Any) -> Any:
    """Convert a value to what ``json.dumps`` can write, leaving out dataclass fields that are None."""
    if value is None or isinstance(value, bool | int | float):
        return value
    if isinstance(value, Enum):
        return value.value
    if isinstance(value, str):
        return value
    if isinstance(value, bytes | bytearray):
        return base64.b64encode(value).decode("ascii")
    if isinstance(value, UUID):
        return str(value)
    if isinstance(value, date):  # also covers datetime
        return value.isoformat()
    if isinstance(value, time):
        return value.strftime("%H:%M:%S")
    if isinstance(value, Mapping):
        return {str(key): to_wire(item) for key, item in value.items()}
    if isinstance(value, list | tuple):
        return [to_wire(item) for item in value]
    if dataclasses.is_dataclass(value):
        kind: type = type(value)
        result: dict[str, Any] = {}
        discriminator = getattr(kind, "_wire_type_", None)
        if discriminator is not None:
            result["type"] = discriminator
        for field in _fields(kind):
            item = getattr(value, field.name)
            if item is not None:
                result[field.wire_name] = to_wire(item)
        return result
    raise TypeError(f"{type(value).__name__} cannot be sent to BotRunner.")


def from_wire(kind: type[T], data: Any) -> T:
    """Build ``kind`` from parsed JSON, raising ValueError when the JSON does not have the expected shape."""
    result: T = _read(kind, data)
    return result


@dataclasses.dataclass(frozen=True, slots=True)
class _Field:
    name: str
    wire_name: str
    kind: Any
    init: bool
    read: Callable[[Any], Any] | None


@cache
def _fields(kind: type) -> tuple[_Field, ...]:
    hints = get_type_hints(kind)
    return tuple(
        _Field(
            name=field.name,
            wire_name=field.metadata.get("wire") or _camel(field.name),
            kind=hints[field.name],
            init=field.init,
            read=field.metadata.get("read"),
        )
        for field in dataclasses.fields(kind)
    )


def _camel(name: str) -> str:
    first, *rest = name.split("_")
    return first + "".join(part.capitalize() for part in rest)


def _read(kind: Any, data: Any) -> Any:
    if kind is Any:
        return data

    origin = get_origin(kind)
    if origin is Union or origin is UnionType:
        if data is None:
            return None
        (kind,) = (option for option in get_args(kind) if option is not NoneType)
        origin = get_origin(kind)

    if origin is list:
        (item_kind,) = get_args(kind)
        return [_read(item_kind, item) for item in _expect(data, list)]
    if origin is dict:
        _, item_kind = get_args(kind)
        # An entry without a value says nothing, so it is left out.
        return {key: _read(item_kind, item) for key, item in _expect(data, dict).items() if item is not None}
    if dataclasses.is_dataclass(kind):
        return _read_dataclass(kind, _expect(data, dict))
    if issubclass(kind, Enum):
        return kind(data if isinstance(data, str | int) else "")
    if kind is str:
        return _expect(data, str)
    if kind is bool:
        return _expect(data, bool)
    if kind is int:
        if isinstance(data, bool):
            raise ValueError("Expected a number, not a boolean.")
        return _expect(data, int)
    if kind is float or kind is Decimal:
        if isinstance(data, bool) or not isinstance(data, int | float):
            raise ValueError(f"Expected a number, not {type(data).__name__}.")
        return float(data) if kind is float else Decimal(str(data))
    if kind is UUID:
        return UUID(_expect(data, str))
    if kind is datetime:
        return datetime.fromisoformat(_expect(data, str))
    raise TypeError(f"{kind!r} cannot be read from BotRunner.")


def _read_dataclass(kind: Any, data: dict[str, Any]) -> Any:
    # Property names are matched without regard to case, and unknown ones are ignored.
    lowered = {key.lower(): item for key, item in data.items()}
    values: dict[str, Any] = {}
    for field in _fields(kind):
        item = lowered.get(field.wire_name.lower())
        if item is None or not field.init:
            continue
        values[field.name] = field.read(item) if field.read else _read(field.kind, item)
    return kind(**values)


def _expect(data: Any, kind: type[T]) -> T:
    if not isinstance(data, kind):
        raise ValueError(f"Expected {kind.__name__}, not {type(data).__name__}.")
    return data
