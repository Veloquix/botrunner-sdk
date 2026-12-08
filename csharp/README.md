# BotRunner SDK for .NET

Build voice, text and web chat bots on the Veloquix BotRunner platform.

BotRunner runs the conversation: it answers the call, speaks, listens, and sends messages. Your bot
decides what happens next. Every time something happens (a call arrives, the caller answers a
question, a chat message comes in) BotRunner POSTs to your webhook, and you reply with what to do.
This SDK receives those calls, checks they really come from BotRunner, and gives you a
`Conversation` to work with.

Requires .NET 10 or later.

## Install

The package is served from the Veloquix package registry:

```sh
dotnet nuget add source https://code.veloquix.com/api/packages/Veloquix/nuget/index.json --name veloquix
dotnet add package Veloquix.BotRunner
```

## Quick start

```csharp
using Veloquix.BotRunner;
using Veloquix.BotRunner.Events;

var builder = WebApplication.CreateBuilder(args);

builder.Services.AddBotRunner<FrontDesk>(options =>
{
    options.AccountId = builder.Configuration["BotRunner:AccountId"];
    options.ApplicationId = builder.Configuration["BotRunner:ApplicationId"];
});

var app = builder.Build();
app.MapBotRunner("/botrunner");
app.Run();

public class FrontDesk : IBotHandler
{
    public Task HandleAsync(Conversation conversation, CancellationToken cancellationToken)
    {
        switch (conversation.Event)
        {
            case CallReceived:
                conversation.Say("greeting", "Thanks for calling.");
                conversation.Ask("ask-name", "Who am I speaking with?").AcceptText();
                break;

            case StringAnswerReceived answer when answer.QuestionName == "ask-name":
                conversation.Variables["name"] = answer.Value;
                conversation.Say("thanks", $"Nice to meet you, {answer.Value}.");
                conversation.End("goodbye");
                break;

            case InvalidAnswerReceived:
                conversation.Ask("ask-name", "Sorry, I missed that. What's your name?").AcceptText();
                break;
        }

        return Task.CompletedTask;
    }
}
```

Give Veloquix the public URL of that endpoint (`https://your-host/botrunner`) as your bot's webhook.
Your account id and application id are shown with the bot's settings.

## How a turn works

1. BotRunner calls your handler with a `Conversation`.
2. `conversation.Event` says what happened. `conversation.LastAction` is the name of the action it
   relates to, which is why every action you queue takes a name.
3. You queue actions (`Say`, `Ask`, `End`, ...). They run in order once your handler returns.
4. Anything you changed in `Variables` or `Tags` is saved with the conversation.

A question waits for the person, so make it the last thing you queue in a turn. If a live phone call
is left with nothing to do, you get a `Stalled` event and one chance to say something before
BotRunner hangs up.

## Asking questions

`Ask` returns the question so you can chain what it accepts:

```csharp
conversation.Ask("ask-zip", "What's your ZIP code?")
    .AcceptNumber(minLength: 5, maxLength: 5);

conversation.Ask("menu", "Say billing or press 1. Say support or press 2.")
    .AcceptMenu(new MenuOption("1", "billing"), new MenuOption("2", "support"))
    .AllowHelp();

conversation.Ask("confirm", "Is that right?").AcceptYesNo();

// Web chat controls
conversation.Ask("pick", "Which order?")
    .ShowChoices(new Choice("A-1", "Tea set"), new Choice("A-2", "Mugs"));

// Let BotRunner interpret a free-form answer for you
conversation.Ask("reason", "How can we help today?")
    .AcceptNaturalLanguage(
        intents: [new NlpIntent("cancel", "Wants to cancel"), new NlpIntent("billing", "Has a billing question")],
        entities: [new NlpEntity("orderId", "The order number", "integer")]);
```

| You accept                | You receive                                                        |
|---------------------------|--------------------------------------------------------------------|
| `AcceptText`              | `StringAnswerReceived`                                             |
| `AcceptNumber`            | `NumericAnswerReceived`                                            |
| `AcceptYesNo`             | `YesNoAnswerReceived`                                              |
| `AcceptMenu`              | `DtmfAnswerReceived`                                               |
| `AcceptNaturalLanguage`   | `NlpAnswerReceived`                                                |
| `AllowHelp` / `AllowDontKnow` / `AllowWait` | `UserWantsHelp` / `UserDoesntKnow` / `UserNeedsTime` then `UserIsReady` |
| anything, unusable answer | `InvalidAnswerReceived` (silence, noise, or no match)              |

## Variables and tags

Variables are named text values that live as long as the conversation. Read and write them like a
dictionary; the SDK works out what changed.

```csharp
conversation.Variables["name"] = "Dana";
string name = conversation.Variables["name"];           // null when not set

conversation.Variables.Set("card", number, sensitive: true);       // kept out of transcripts
conversation.Variables.Set("tier", "gold", shareWithAgent: true);   // shown to a human agent on handoff

conversation.Variables.Set("order", new Order(42, ["tea"]));        // stored as JSON
var order = conversation.Variables.Get<Order>("order");
int visits = conversation.Variables.Get<int>("visits");

conversation.Variables.Remove("scratch");

conversation.Tags.Add("billing");
```

Use `Placeholder.Variable("name")` inside any text BotRunner speaks or sends to have the variable's
value filled in at that moment, and `Placeholder.Secret("api-key")` for an application secret.

Some settings are kept in the conversation too, as plain properties: `Language`, `TimeZone`,
`Failures` (a counter for your own retry logic), `SaveCustomerHistory`, `CustomerHistoryDetails`,
`ParkConversation` and `ParkingMinutes`.

## Routing a larger bot

`BotRouter` sends each turn to a function, so the bot does not become one long switch:

```csharp
var bot = new BotRouter()
    .OnStart(Greet)                                  // first turn of a conversation
    .On("ask-name", HandleName)                      // what follows the action named "ask-name"
    .OnEvent<ConversationEnded>(SaveNotes)           // an event type, whatever came before
    .Otherwise(Fallback);

builder.Services.AddBotRunner(bot, options => { ... });
```

## Languages

`conversation.Language` is the language the bot speaks and listens in; it starts as `en-US`.
Language codes are in `Languages`, e.g. `Languages.Spanish.Mexico`. To keep your wording per
language, fill `options.Messages` at startup and read it with `conversation.Text("greeting")`.

## Who is on the other end

For web chat, email and text conversations, `conversation.Sender` describes the person. The identity
members (`Id`, `Name`, `Email`, `Phone`, `Attribute(...)`) are only filled in when
`Sender.IsVerified` is true. Everything else there is supplied by the sender and proves nothing.

For calls, `conversation.UserNumber` and `conversation.BotNumber` are the two phone numbers.

## Handing off

```csharp
conversation.Say("hold", "Let me get someone for you.");
conversation.DialSkill("find-agent", "reception");
// next turn: ConnectionMade -> conversation.Connect("bridge"), or ConnectionMissed -> take a message
```

`EnterQueue` holds the caller in a call queue, `ConnectWithTranslation` bridges with live
translation, `TransferToBot` hands the caller to another of your bots, and `RecordMessage` takes a
voicemail.

## Language models

Hand part of the conversation to a language model by queueing an `LlmChat`. You describe the job
and the ways it can end; the model talks to the person and comes back with an `LlmComplete` event.

```csharp
conversation.Add(new LlmChat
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

// later
case LlmComplete done when !done.Outcome.IsFailure:
    var day = done.Outcome.Values["day"];
```

Add `FunctionCall` tools to let the model call your code: you receive `LlmToolCalls` and reply with
`conversation.AnswerToolCalls(...)`. `LlmOnePass` runs the model once on a piece of text without
talking to the person, and `conversation.Analyze(...)` is a lighter way to classify or extract from
text you already have.

## Secrets and files

Secrets and files attached to your application are listed in `conversation.SecretNames` and
`conversation.Files`. Fetch them with your bot's own application token:

```csharp
var apiKey = await conversation.GetSecretAsync(applicationToken, "crm-key", cancellationToken);
var prompt = await conversation.GetFileAsync(applicationToken, "prompts/support.json", cancellationToken);
```

## Hosting without ASP.NET Core

`BotRunnerWebhook` does the same work with no web framework, for a serverless function or anything
else that can receive an HTTP POST:

```csharp
var webhook = new BotRunnerWebhook(options);
var result = await webhook.ProcessAsync(authorizationHeader, requestBody, handler, cancellationToken);
// reply with result.StatusCode and, when not null, result.Body as application/json
```

## Testing your bot

`Conversation.FromJson` builds a conversation from a webhook body without any network or
authentication, and `ToResponseJson` shows what would be sent back:

```csharp
var conversation = Conversation.FromJson(File.ReadAllText("call-received.json"));
await new FrontDesk().HandleAsync(conversation, CancellationToken.None);

Assert.Equal("ask-name", conversation.Actions[^1].Name);
```

Sample webhook bodies are in [`spec/fixtures`](https://code.veloquix.com/Veloquix/botrunner-sdk/src/branch/trunk/spec/fixtures).

## Security

Every call is refused with `401` unless it carries a valid, unexpired token issued for your account
and application. Serve the webhook over HTTPS. If one endpoint serves several bots, set
`options.Authorize` to decide which account and application pairs to accept.
