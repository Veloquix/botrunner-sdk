"""The conversation's tags."""

from __future__ import annotations

from collections.abc import Iterable, Iterator, MutableSet


class Tags(MutableSet[str]):
    """The conversation's tags: short labels for reporting and searching, such as "billing" or "escalated".

    Add and remove them freely; the SDK reports what changed with your response.
    """

    def __init__(self, original: Iterable[str] | None = None) -> None:
        self._original = list(original or [])
        self._current = list(dict.fromkeys(self._original))

    def __contains__(self, tag: object) -> bool:
        return tag in self._current

    def __iter__(self) -> Iterator[str]:
        return iter(self._current)

    def __len__(self) -> int:
        return len(self._current)

    def __repr__(self) -> str:
        return f"Tags({self._current!r})"

    def add(self, tag: str) -> None:
        """Add a tag; adding one that is blank or already there does nothing."""
        if tag and tag.strip() and tag not in self._current:
            self._current.append(tag)

    def discard(self, tag: str) -> None:
        """Remove a tag if it is there."""
        if tag in self._current:
            self._current.remove(tag)

    def _added(self) -> list[str]:
        return [tag for tag in self._current if tag not in self._original]

    # Every copy of a removed tag is named so none is left behind.
    def _removed(self) -> list[str]:
        return [tag for tag in self._original if tag not in self._current]
