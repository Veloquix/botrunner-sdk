# BotRunner SDK for TypeScript and JavaScript

Build voice, text and web chat bots on the Veloquix BotRunner platform.

BotRunner runs the conversation: it answers the call, speaks, listens, and sends messages. Your bot
decides what happens next. Every time something happens (a call arrives, the caller answers a
question, a chat message comes in) BotRunner POSTs to your webhook, and you reply with what to do.
This SDK receives those calls, checks they really come from BotRunner, and gives you a
`Conversation` to work with.

Requires Node.js 20 or later. The package is ESM-only and ships its own TypeScript types.

## Install

The package is served from the Veloquix package registry, so point the `@veloquix` scope at it
first:

```sh
npm config set @veloquix:registry https://code.veloquix.com/api/packages/Veloquix/npm/
npm install @veloquix/botrunner
```

## Quick start

```ts
import { createServer } from "node:http";
import { createBotRunner, type Conversation } from "@veloquix/botrunner";

const bot = createBotRunner({
  accountId: process.env.BOTRUNNER_ACCOUNT_ID,
  applicationId: process.env.BOTRUNNER_APPLICATION_ID,
});

function frontDesk(conversation: Conversation): void {
  const event = conversation.event;

  switch (event.type) {
    case "CallReceived":
      conversation.say("greeting", "Thanks for calling.");
      conversation.ask("ask-name", "Who am I speaking with?").acceptText();
      break;

    case "StringAnswerReceived":
      if (event.questionName === "ask-name") {
        conversation.variables.set("name", event.value);
        conversation.say("thanks", `Nice to meet you, ${event.value}.`);
        conversation.end("goodbye");
      }
      break;

    case "InvalidAnswerReceived":
      conversation.ask("ask-name", "Sorry, I missed that. What's your name?").acceptText();
      break;
  }
}

createServer(bot.node(frontDesk)).listen(3000);
```

Give Veloquix the public URL of that server (`https://your-host/`) as your bot's webhook. Your
account id and application id are shown with the bot's settings.

A handler is a function that takes the `Conversation`; it may be `async`. Using Express, Hono, a
serverless platform or something else? See [Hosting](#hosting).

## How a turn works

1. BotRunner calls your handler with a `Conversation`.
2. `conversation.event` says what happened. `conversation.lastAction` is the name of the action it
   relates to, which is why every action you queue takes a name.
3. You queue actions (`say`, `ask`, `end`, ...). They run in order once your handler returns.
4. Anything you changed in `variables` or `tags` is saved with the conversation.

A question waits for the person, so make it the last thing you queue in a turn. If a live phone call
is left with nothing to do, you get a `Stalled` event and one chance to say something before
BotRunner hangs up.

Events are told apart by their `type`, and switching on it narrows each case to that event's own
properties. A newer BotRunner may send an event this version of the SDK does not know; it arrives
with the type `Unknown`, BotRunner's name for it in `name`, and the JSON as sent in `raw`. Handle it
with `case "Unknown":` or `default:`. `isEvent(event, "CallReceived")` checks for one type in an
`if`, and `isAnswer(event)` is true for every kind of answer to a question.

## Asking questions

`ask` returns the question so you can chain what it accepts:

```ts
conversation.ask("ask-zip", "What's your ZIP code?").acceptNumber({ minLength: 5, maxLength: 5 });

conversation
  .ask("menu", "Say billing or press 1. Say support or press 2.")
  .acceptMenu({ key: "1", keywords: ["billing"] }, { key: "2", keywords: ["support"] })
  .allowHelp();

conversation.ask("confirm", "Is that right?").acceptYesNo();

// Web chat controls
conversation
  .ask("pick", "Which order?")
  .showChoices({ value: "A-1", label: "Tea set" }, { value: "A-2", label: "Mugs" });

conversation.ask("when", "Which day suits you?").showDatePicker({ minimum: "2026-01-01", maximum: "2026-12-31" });

// Let BotRunner interpret a free-form answer for you
conversation.ask("reason", "How can we help today?").acceptNaturalLanguage({
  intents: [
    { name: "cancel", description: "Wants to cancel" },
    { name: "billing", description: "Has a billing question" },
  ],
  entities: [{ name: "orderId", description: "The order number", dataType: "integer" }],
});
```

| You accept                                  | You receive (`event.type`)                                              |
|---------------------------------------------|-------------------------------------------------------------------------|
| `acceptText`                                | `StringAnswerReceived`                                                  |
| `acceptNumber`                              | `NumericAnswerReceived`                                                 |
| `acceptYesNo`                               | `YesNoAnswerReceived`                                                   |
| `acceptMenu`                                | `DTMFAnswerReceived`                                                    |
| `acceptNaturalLanguage`                     | `NLPAnswerReceived`                                                     |
| `allowHelp` / `allowDontKnow` / `allowWait` | `UserWantsHelp` / `UserDoesntKnow` / `UserNeedsTime` then `UserIsReady` |
| anything, unusable answer                   | `InvalidAnswerReceived` (silence, noise, or no match)                   |

## Variables and tags

Variables are named text values that live as long as the conversation. Read and write them like a
`Map`; the SDK works out what changed.

```ts
conversation.variables.set("name", "Dana");
const name = conversation.variables.get("name"); // undefined when not set

conversation.variables.set("card", cardNumber, { sensitive: true }); // kept out of transcripts
conversation.variables.set("tier", "gold", { shareWithAgent: true }); // shown to a human agent on handoff

conversation.variables.set("order", { id: 42, items: ["tea"] }); // stored as JSON
const order = conversation.variables.getJson<Order>("order");
const visits = conversation.variables.getNumber("visits", 0);
const optedIn = conversation.variables.getBoolean("opted-in");

conversation.variables.delete("scratch"); // so does set("scratch", undefined)

conversation.tags.add("billing");
```

Numbers and booleans are stored as plain text (`3`, `1.5`, `true`); objects and arrays as JSON.
`set(name, value)` leaves the flags of an existing variable as they are; passing the options
replaces them.

Use `Placeholder.variable("name")` inside any text BotRunner speaks or sends to have the variable's
value filled in at that moment, and `Placeholder.secret("api-key")` for an application secret.

Some settings are kept in the conversation too, as plain properties: `language`, `timeZone`,
`failures` (a counter for your own retry logic), `saveCustomerHistory`, `customerHistoryDetails`,
`parkConversation` and `parkingMinutes`.

## Routing a larger bot

`BotRouter` sends each turn to a function, so the bot does not become one long switch:

```ts
import { BotRouter } from "@veloquix/botrunner";

const router = new BotRouter()
  .onStart(greet) // first turn of a conversation
  .on("ask-name", handleName) // what follows the action named "ask-name"
  .onEvent("ConversationEnded", saveNotes) // an event type, whatever came before
  .otherwise(fallback);

createServer(bot.node(router)).listen(3000);
```

Every route receives the conversation. A function given to `onEvent` also receives the event,
already narrowed: `(conversation, event) => { if (event.byUser) ... }`.

## Languages

`conversation.language` is the language the bot speaks and listens in; it starts as `en-US`.
Language codes are in `Languages`, e.g. `Languages.Spanish.Mexico`. To keep your wording per
language, pass a `MessageCatalog` as the `messages` option at startup and read it with
`conversation.text("greeting")`:

```ts
const bot = createBotRunner({
  accountId,
  applicationId,
  messages: new MessageCatalog({
    greeting: { "en-US": "Thanks for calling.", "es-MX": "Gracias por llamar." },
  }),
});
```

## Who is on the other end

For web chat, email and text conversations, `conversation.sender` describes the person. The identity
members (`id`, `name`, `email`, `phone`, `attribute(...)`) are only filled in when
`sender.isVerified` is true. Everything else there is supplied by the sender and proves nothing.

For calls, `conversation.userNumber` and `conversation.botNumber` are the two phone numbers.

## Handing off

```ts
conversation.say("hold", "Let me get someone for you.");
conversation.dialSkill("find-agent", "reception");
// next turn: ConnectionMade -> conversation.connect("bridge"), or ConnectionMissed -> take a message
```

`enterQueue` holds the caller in a call queue, `connectWithTranslation` bridges with live
translation, `transferToBot` hands the caller to another of your bots, and `recordMessage` takes a
voicemail.

## Language models

Hand part of the conversation to a language model by queueing an `LlmChat` action. You describe the
job and the ways it can end; the model talks to the person and comes back with an `LLMComplete`
event.

```ts
conversation.add({
  type: "LlmChat",
  name: "book",
  prompt: {
    topic: "Book an appointment for the caller.",
    tools: [{ type: "RequestInput" }],
    outcomes: [
      ExpectedOutcome.values(
        "BOOKED",
        "Booked",
        "An appointment was agreed.",
        { name: "day", description: "The day" },
        { name: "time", description: "The time" },
      ),
    ],
  },
});

// later
if (event.type === "LLMComplete" && event.outcome && !event.outcome.isFailure) {
  const day = event.outcome.values.day;
}
```

Actions without a shortcut method are plain objects with a `type`, queued with `conversation.add`.
Add `FunctionCall` tools to let the model call your code: you receive `LLMToolCalls` and reply with
`conversation.answerToolCalls(...)`. An `LlmOnePass` action runs the model once on a piece of text
without talking to the person, and `conversation.analyze(...)` is a lighter way to classify or
extract from text you already have.

## Secrets and files

Secrets and files attached to your application are listed in `conversation.secretNames` and
`conversation.files`. Fetch them with your bot's own application token:

```ts
const apiKey = await conversation.getSecret(applicationToken, "crm-key");
const prompt = await conversation.getFile(applicationToken, "prompts/support.json");
```

## Hosting

`createBotRunner` returns one object that fits whatever serves your endpoint.

**Fetch API runtimes** (Hono, Bun, Deno, Cloudflare Workers, Next.js route handlers):
`bot.fetch(handler)` is a function from `Request` to `Response`.

```ts
const respond = bot.fetch(frontDesk);

app.post("/botrunner", (c) => respond(c.req.raw)); // Hono
export const POST = respond; // Next.js route handler
```

**Node's `http` module:** `bot.node(handler)` is a request listener, as in the quick start.

**Express:** use [`@veloquix/botrunner-express`](https://code.veloquix.com/Veloquix/botrunner-sdk).

**Anything else** that can receive an HTTP POST, such as a serverless function: `bot.handle` does
the same work with no web framework.

```ts
const result = await bot.handle({ authorization: authorizationHeader, body: requestBody }, frontDesk);
// reply with result.status and, when present, result.body as application/json
```

The body may be the JSON text, its bytes, or the object a body parser already made of it.

## Testing your bot

`Conversation.fromJson` builds a conversation from a webhook body without any network or
authentication, and `toResponse` (or `toResponseJson`) shows what would be sent back:

```ts
const conversation = Conversation.fromJson(readFileSync("call-received.json", "utf8"));
await frontDesk(conversation);

assert.equal(conversation.actions.at(-1)?.name, "ask-name");
```

Sample webhook bodies are in `spec/fixtures` in the
[SDK repository](https://code.veloquix.com/Veloquix/botrunner-sdk).

## Security

Every call is refused with `401` unless it carries a valid, unexpired token issued for your account
and application. Serve the webhook over HTTPS. If one endpoint serves several bots, set the
`authorize` option to decide which account and application pairs to accept. Refused calls are
reported with `console.warn`; pass a `logger` option to send them elsewhere.

Misuse of the SDK, a misconfiguration, or a request BotRunner refuses throws a `BotRunnerError`.
