# BotRunner guide for .NET

Start with the [webhook example](README.md) and use these patterns in your handler. See [BotRunner concepts](../Concepts.md) for how turns work and what to trust in a request.

## Questions

`AcceptYesNo` produces a `YesNoAnswerReceived` event. Handle `InvalidAnswerReceived` to retry or take another path when BotRunner can't use the answer.

```csharp
conversation.Ask("confirm", "Is that right?").AcceptYesNo();
```

For web chat, you can also present a list of choices.

```csharp
conversation.Ask("pick", "Which order?")
    .ShowChoices(new Choice("A-1", "Tea set"), new Choice("A-2", "Mugs"));
```

## Conversation state

Variables and tags persist across turns. The SDK sends changes back with your reply.

```csharp
conversation.Variables["name"] = "Dana";
conversation.Variables.Set("tier", "gold", shareWithAgent: true);
conversation.Tags.Add("billing");
```

Use `sensitive: true` when setting a sensitive variable. `Placeholder.Variable("name")` inserts a variable into a message at runtime. To localize messages, populate `options.Messages` and use `conversation.Text("greeting")`.

## Routing turns

Register handlers by event, conversation start, or the name of the last action. The router uses the first match in that order, then the fallback.

```csharp
var bot = new BotRouter()
    .OnStart(Greet)
    .On("ask-name", HandleName)
    .OnEvent<ConversationEnded>(SaveNotes)
    .Otherwise(Fallback);

builder.Services.AddBotRunner(bot, ConfigureOptions);
```

## Handing off a call

```csharp
conversation.Say("hold", "Let me get someone for you.");
conversation.ConnectCallToSkill("to-reception", "reception");
```

BotRunner rings the skill's agents and locations, plays the caller a ring, and joins whoever answers. One `ConnectCallFinished` event follows, and its `Outcome` says how it went: `Connected`, `NoAnswer`, `Refused`, `Unavailable`, `Closed`, `NotFound` or `CallerHungUp`. No `Ready` arrives while the phone rings, and after `Connected` the next event is `ConversationEnded`, because either side hanging up ends the conversation.

To reach one agent or one of the account's locations, name it instead of a skill. A phone number works the same way.

```csharp
conversation.ConnectCall("to-pat", ConnectCall.Agent(agentId));
conversation.ConnectCall("to-downtown", ConnectCall.Location(locationId));
```

A caller who hangs up while the phone rings stops the ring. To let it ring on and tell whoever answers, pass the words to say. `ConnectCallFinished` then arrives, as `CallerHungUp`, only after they have heard them and been hung up on.

```csharp
conversation.ConnectCallToSkill("to-reception", "reception", politeHangup: "Sorry, the caller hung up.");
```

`DialSkill` and `Dial` followed by `Connect` do the same work in three steps, for a bot that wants a queue, a word with the agent before the join, or its own rule for hang-ups. With those, handle `ConnectionMade` to connect the caller to the agent and `ConnectionMissed` to try another destination or take a message, and answer the `Ready` that arrives while the phone is still ringing with no actions.

## Language models

Queue `LLMChat` to let a model talk to the caller. Define named outcomes so your handler can decide what to do when it receives `LLMComplete`.

```csharp
conversation.Add(new LLMChat
{
    Name = "book",
    Prompt = new Prompt
    {
        Topic = "Book an appointment for the caller.",
        Tools = [new RequestInput()],
        Outcomes =
        [
            ExpectedOutcome.Values("BOOKED", "Booked", "An appointment was agreed.",
                new Field("day", "The day"), new Field("time", "The time"))
        ]
    }
});
```

To let the model call your code, add a `FunctionCall` tool. Handle `LLMToolCalls` and return the results with `AnswerToolCalls`.

## Application secrets and files

Pass your bot's application token to retrieve an attached secret or file.

```csharp
var apiKey = await conversation.GetSecretAsync(applicationToken, "crm-key", cancellationToken);
var prompt = await conversation.GetFileAsync(applicationToken, "prompts/support.json", cancellationToken);
```

## Hosting

`BotRunnerWebhook` does the same work with no web framework, for a serverless function or anything
else that can receive an HTTP POST.

```csharp
var webhook = new BotRunnerWebhook(options);
var result = await webhook.ProcessAsync(authorizationHeader, requestBody, handler, cancellationToken);
// reply with result.StatusCode and, when not null, result.Body as application/json
```

For a webhook that serves multiple bots, use `BotRunnerOptions.Authorize` to allow the account and application pairs you serve.

## Testing

Use a [sample request](https://code.veloquix.com/Veloquix/botrunner-sdk/src/branch/trunk/spec/fixtures) to exercise a handler locally.

```csharp
var conversation = Conversation.FromJson(File.ReadAllText("call-received.json"));
await new FrontDesk().HandleAsync(conversation, CancellationToken.None);

Assert.Equal("ask-name", conversation.Actions[^1].Name);
```
