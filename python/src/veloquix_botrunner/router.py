"""Sends each turn of a larger bot to the function registered for it."""

from __future__ import annotations

from collections.abc import Callable
from typing import TypeVar, overload

from .conversation import Conversation
from .events import BotEvent

Handler = Callable[[Conversation], object]
"""A bot: a function taking the conversation. It may be ``async``; whatever else it returns is ignored."""

_H = TypeVar("_H", bound=Handler)


class BotRouter:
    """A handler that sends each turn to the function registered for it.

    A larger bot then does not become one long ``match``. Routes are tried in this order: by event type,
    the start of a conversation, by the name of the last action, then the fallback. Each registration
    method works as a decorator and returns the function unchanged.
    """

    def __init__(self) -> None:
        self._by_event: list[tuple[type[BotEvent], Handler]] = []
        self._by_action: dict[str, Handler] = {}
        self._start: Handler | None = None
        self._fallback: Handler | None = None

    def on_start(self, handler: _H) -> _H:
        """Handle the first turn of a conversation, before any action has run."""
        self._start = handler
        return handler

    @overload
    def on_event(self, event_type: type[BotEvent], handler: None = None) -> Callable[[_H], _H]: ...
    @overload
    def on_event(self, event_type: type[BotEvent], handler: _H) -> _H: ...
    def on_event(self, event_type: type[BotEvent], handler: _H | None = None) -> _H | Callable[[_H], _H]:
        """Handle every event of the given class, whatever the last action was."""

        def register(handler: _H) -> _H:
            self._by_event.append((event_type, handler))
            return handler

        return register if handler is None else register(handler)

    @overload
    def on(self, action_name: str, handler: None = None) -> Callable[[_H], _H]: ...
    @overload
    def on(self, action_name: str, handler: _H) -> _H: ...
    def on(self, action_name: str, handler: _H | None = None) -> _H | Callable[[_H], _H]:
        """Handle what follows the action with this name, e.g. the answer to a question."""

        def register(handler: _H) -> _H:
            self._by_action[action_name] = handler
            return handler

        return register if handler is None else register(handler)

    def otherwise(self, handler: _H) -> _H:
        """Handle anything no other route matched."""
        self._fallback = handler
        return handler

    def __call__(self, conversation: Conversation) -> object:
        """Run the function registered for this turn and return what it returned."""
        for event_type, handler in self._by_event:
            if isinstance(conversation.event, event_type):
                return handler(conversation)

        if conversation.last_action is None and self._start is not None:
            return self._start(conversation)

        if conversation.last_action is not None and conversation.last_action in self._by_action:
            return self._by_action[conversation.last_action](conversation)

        return self._fallback(conversation) if self._fallback is not None else None
