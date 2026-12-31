# BotRunner guide for JavaScript and TypeScript

Start with the [webhook example](README.md) and use these patterns in your handler. See [BotRunner concepts](../../../Concepts.md) for how turns work and what to trust in a request.

## Questions

`acceptYesNo` produces a `YesNoAnswerReceived` event. Handle `InvalidAnswerReceived` to retry or take another path when BotRunner can't use the answer.

```ts
conversation.ask("confirm", "Is that right?").acceptYesNo();
```

For web chat, you can also present a list of choices.

```ts
conversation.ask("pick", "Which order?")
  .showChoices({ value: "A-1", label: "Tea set" }, { value: "A-2", label: "Mugs" });
```

## Conversation state

Variables and tags persist across turns. The SDK sends changes back with your reply.

```ts
conversation.variables.set("name", "Dana");
conversation.variables.set("tier", "gold", { shareWithAgent: true });
conversation.tags.add("billing");
```

Use `{ sensitive: true }` when setting a sensitive variable. `Placeholder.variable("name")` inserts a variable into a message at runtime. To localize messages, pass a `MessageCatalog` as the `messages` option and use `conversation.text("greeting")`.

## Routing turns

Register handlers by event, conversation start, or the name of the last action. The router uses the first match in that order, then the fallback.

```ts
import { BotRouter } from "@veloquix/botrunner";

const router = new BotRouter()
  .onStart(greet)
  .on("ask-name", handleName)
  .onEvent("ConversationEnded", saveNotes)
  .otherwise(fallback);

createServer(bot.node(router)).listen(3000);
```

## Handing off a call

```ts
conversation.say("hold", "Let me get someone for you.");
conversation.connectCallToSkill("to-reception", "reception");
```

BotRunner rings the skill's agents and locations, plays the caller a ring, and joins whoever answers. One `ConnectCallFinished` event follows, and its `outcome` says how it went: `Connected`, `NoAnswer`, `Refused`, `Unavailable`, `Closed`, `NotFound` or `CallerHungUp`. No `Ready` arrives while the phone rings, and after `Connected` the next event is `ConversationEnded`, because either side hanging up ends the conversation.

To reach one agent or one of the account's locations, name it instead of a skill. A phone number works the same way.

```ts
conversation.connectCall("to-pat", ConnectCall.agent(agentId));
conversation.connectCall("to-downtown", ConnectCall.location(locationId));
```

A caller who hangs up while the phone rings stops the ring. To let it ring on and tell whoever answers, pass the words to say. `ConnectCallFinished` then arrives, as `CallerHungUp`, only after they have heard them and been hung up on.

```ts
conversation.connectCallToSkill("to-reception", "reception", { politeHangup: "Sorry, the caller hung up." });
```

`dialSkill` and `dial` followed by `connect` do the same work in three steps, for a bot that wants a queue, a word with the agent before the join, or its own rule for hang-ups. With those, handle `ConnectionMade` to connect the caller to the agent and `ConnectionMissed` to try another destination or take a message, and answer the `Ready` that arrives while the phone is still ringing with no actions.

## Language models

Queue `LLMChat` to let a model talk to the caller. Define named outcomes so your handler can decide what to do when it receives `LLMComplete`.

```ts
conversation.add({
  type: "LLMChat",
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
```

To let the model call your code, add a `FunctionCall` tool. Handle `LLMToolCalls` and return the results with `answerToolCalls`.

## Application secrets and files

Pass your bot's application token to retrieve an attached secret or file.

```ts
const apiKey = await conversation.getSecret(applicationToken, "crm-key");
const prompt = await conversation.getFile(applicationToken, "prompts/support.json");
```

## Hosting

The core SDK supports Node's HTTP server through `bot.node(handler)`. An Express app can use the [Express adapter](../botrunner-express/README.md).

Where your framework takes a Fetch `Request` and returns a `Response`, use `bot.fetch(handler)`. For example, in a Next.js route handler.

```ts
export const POST = bot.fetch(frontDesk);
```

Use `bot.handle` when your function receives the authorization header and request body separately.

```ts
const result = await bot.handle({ authorization: authorizationHeader, body: requestBody }, frontDesk);
// reply with result.status and, when present, result.body as application/json
```

For a webhook that serves multiple bots, use the `authorize` option to allow the account and application pairs you serve.

## Testing

Use a [sample request](../../../spec/fixtures) to exercise a handler locally.

```ts
const conversation = Conversation.fromJson(readFileSync("call-received.json", "utf8"));
await frontDesk(conversation);

assert.equal(conversation.actions.at(-1)?.name, "ask-name");
```
