import type { Conversation } from "./conversation.js";
import type { BotEvent, EventOf } from "./events.js";

/**
 * Your bot as a function. BotRunner calls it every time something happens in a conversation; look at
 * `conversation.event`, queue what should happen next on the conversation, and return.
 */
export type BotHandlerFunction = (conversation: Conversation) => void | Promise<void>;

/**
 * Your bot: a function, or an object with a `handle` method such as a {@link BotRouter} or a class
 * of your own.
 */
export type BotHandler = BotHandlerFunction | { handle(conversation: Conversation): void | Promise<void> };

/** A function a {@link BotRouter} sends events of one type to; it receives the event already narrowed. */
export type EventHandlerFunction<T extends BotEvent["type"]> = (
  conversation: Conversation,
  event: EventOf<T>,
) => void | Promise<void>;

/** Runs a bot for one turn, whichever form it takes. */
export async function runHandler(handler: BotHandler, conversation: Conversation): Promise<void> {
  await (typeof handler === "function" ? handler(conversation) : handler.handle(conversation));
}

/**
 * A handler that sends each turn to the function registered for it, so a larger bot does not become
 * one long switch. Routes are tried in this order: by event type, the start of the conversation, by
 * the name of the last action, then the fallback.
 */
export class BotRouter {
  readonly #byEvent: { type: string; handler: (conversation: Conversation, event: BotEvent) => void | Promise<void> }[] = [];
  readonly #byAction = new Map<string, BotHandlerFunction>();
  #start: BotHandlerFunction | undefined;
  #fallback: BotHandlerFunction | undefined;

  /** Handles the first turn of a conversation, before any action has run. */
  onStart(handler: BotHandlerFunction): this {
    this.#start = handler;
    return this;
  }

  /**
   * Handles every event of the given type, whatever the last action was. The type `Unknown` takes
   * the events this SDK does not know.
   */
  onEvent<T extends BotEvent["type"]>(type: T, handler: EventHandlerFunction<T>): this {
    // The route only ever receives events of its own type.
    this.#byEvent.push({ type, handler: (conversation, event) => handler(conversation, event as EventOf<T>) });
    return this;
  }

  /** Handles what follows the action with this name, e.g. the answer to a question. */
  on(actionName: string, handler: BotHandlerFunction): this {
    this.#byAction.set(actionName, handler);
    return this;
  }

  /** Handles anything no other route matched. */
  otherwise(handler: BotHandlerFunction): this {
    this.#fallback = handler;
    return this;
  }

  /** Sends one turn to the function registered for it. */
  async handle(conversation: Conversation): Promise<void> {
    const event = conversation.event;
    const byEvent = this.#byEvent.find((route) => route.type === event.type);
    if (byEvent) {
      await byEvent.handler(conversation, event);
      return;
    }

    const lastAction = conversation.lastAction;
    if (lastAction === undefined && this.#start) {
      await this.#start(conversation);
      return;
    }

    const byAction = lastAction === undefined ? undefined : this.#byAction.get(lastAction);
    await (byAction ?? this.#fallback)?.(conversation);
  }
}
