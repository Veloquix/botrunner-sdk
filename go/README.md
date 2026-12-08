# BotRunner SDK for Go

Build voice, text and web chat bots on the Veloquix BotRunner platform.

BotRunner runs the conversation: it answers the call, speaks, listens, and sends messages. Your bot
decides what happens next. Every time something happens (a call arrives, the caller answers a
question, a chat message comes in) BotRunner POSTs to your webhook, and you reply with what to do.
This SDK receives those calls, checks they really come from BotRunner, and gives you a
`Conversation` to work with.

Requires Go 1.23 or later. The module has no dependencies outside the standard library.

## Install

The module is served from the Veloquix package registry, so point Go at it first:

```sh
go env -w GOPROXY=https://code.veloquix.com/api/packages/Veloquix/go,https://proxy.golang.org,direct
go env -w GONOSUMDB=code.veloquix.com
go get code.veloquix.com/veloquix/botrunner-sdk/go
```

```go
import botrunner "code.veloquix.com/veloquix/botrunner-sdk/go"
```

## Quick start

```go
package main

import (
	"context"
	"log"
	"net/http"
	"os"

	botrunner "code.veloquix.com/veloquix/botrunner-sdk/go"
)

func main() {
	bot, err := botrunner.New(botrunner.Options{
		AccountID:     os.Getenv("BOTRUNNER_ACCOUNT_ID"),
		ApplicationID: os.Getenv("BOTRUNNER_APPLICATION_ID"),
	})
	if err != nil {
		log.Fatal(err)
	}

	http.Handle("/botrunner", bot.Handler(botrunner.HandlerFunc(frontDesk)))
	log.Fatal(http.ListenAndServe(":8080", nil))
}

func frontDesk(ctx context.Context, c *botrunner.Conversation) error {
	switch event := c.Event.(type) {
	case *botrunner.CallReceived:
		c.Say("greeting", "Thanks for calling.")
		c.Ask("ask-name", "Who am I speaking with?").AcceptText(botrunner.StringInput{})

	case *botrunner.StringAnswerReceived:
		if event.QuestionName == "ask-name" {
			c.Variables.Set("name", event.Value)
			c.Say("thanks", "Nice to meet you, "+event.Value+".")
			c.End("goodbye")
		}

	case *botrunner.InvalidAnswerReceived:
		c.Ask("ask-name", "Sorry, I missed that. What's your name?").AcceptText(botrunner.StringInput{})
	}
	return nil
}
```

Give Veloquix the public URL of that endpoint (`https://your-host/botrunner`) as your bot's webhook.
Your account id and application id are shown with the bot's settings.

## How a turn works

1. BotRunner calls your handler with a `*Conversation`.
2. `c.Event` says what happened; use a type switch on it. `c.LastAction` is the name of the action
   it relates to, which is why every action you queue takes a name.
3. You queue actions (`Say`, `Ask`, `End`, ...). They run in order once your handler returns.
4. Anything you changed in `c.Variables` or `c.Tags` is saved with the conversation.

A question waits for the person, so make it the last thing you queue in a turn. If a live phone call
is left with nothing to do, you get a `*Stalled` event and one chance to say something before
BotRunner hangs up.

Returning an error from your handler answers the call with `500` and sends nothing to BotRunner.
The methods that queue actions do not return errors, so they can be chained. A mistake, such as
asking on a channel that is not open or leaving out a prompt, fails the turn the same way;
`c.Err()` reports it early if you want to check.

### Shortcuts and action structs

The shortcut methods (`c.Say`, `c.Dial`, ...) take only what an action cannot do without. For
anything more, fill in the action struct and queue it with `c.Add`:

```go
c.Add(&botrunner.Talk{
	Name:          "greeting",
	Message:       "Thanks for calling Dr. Seda.",
	SpokenMessage: "Thanks for calling Dr. say-duh.",
})
```

The zero value of every field is its default, so a struct literal only names what you change:

- A flag that is normally on is spelled as its opposite: `DoNotRecord`, `NoInterruption`,
  `SkipAnsweringMachineDetection`.
- A number or duration whose default is not zero uses that default when left at zero: a
  `DialConnection` rings for 30 seconds unless you set `Timeout`.
- Where zero is a setting of its own the field is a pointer and nil means the default; set it with
  `botrunner.Ptr`, as in `UpdateEvery: botrunner.Ptr(30 * time.Second)`.

Ids (connections, queues, skills, applications) are strings.

## Asking questions

`Ask` returns the question so you can chain what it accepts:

```go
c.Ask("ask-zip", "What's your ZIP code?").
	AcceptNumber(botrunner.NumericInput{MinLength: 5, MaxLength: 5})

c.Ask("menu", "Say billing or press 1. Say support or press 2.").
	AcceptMenu(botrunner.NewMenuOption("1", "billing"), botrunner.NewMenuOption("2", "support")).
	AllowHelp()

c.Ask("confirm", "Is that right?").AcceptYesNo()

// Web chat controls
c.Ask("pick", "Which order?").
	ShowChoices(botrunner.Choice{Value: "A-1", Label: "Tea set"}, botrunner.Choice{Value: "A-2", Label: "Mugs"})

// Let BotRunner interpret a free-form answer for you
c.Ask("reason", "How can we help today?").
	AcceptNaturalLanguage(botrunner.NLPInput{
		Intents: []botrunner.NLPIntent{
			{Name: "cancel", Description: "Wants to cancel"},
			{Name: "billing", Description: "Has a billing question"},
		},
		Entities: []botrunner.NLPEntity{
			{Name: "orderId", Description: "The order number", DataType: "integer"},
		},
	})

// Further settings live on the question itself
question := c.Ask("ask-card", "What's the card number?")
question.Sensitive = true
question.SpokenMessage = "What is the card number?"
question.AcceptNumber(botrunner.NumericInput{MinLength: 15, MaxLength: 16})
```

| You accept                | You receive                                                        |
|---------------------------|--------------------------------------------------------------------|
| `AcceptText`              | `*StringAnswerReceived`                                            |
| `AcceptNumber`            | `*NumericAnswerReceived`                                           |
| `AcceptYesNo`             | `*YesNoAnswerReceived`                                             |
| `AcceptMenu`              | `*DTMFAnswerReceived`                                              |
| `AcceptNaturalLanguage`   | `*NLPAnswerReceived`                                               |
| `AllowHelp` / `AllowDontKnow` / `AllowWait` | `*UserWantsHelp` / `*UserDoesntKnow` / `*UserNeedsTime` then `*UserIsReady` |
| anything, unusable answer | `*InvalidAnswerReceived` (silence, noise, or no match)             |

Every answer event also satisfies the `botrunner.Answer` interface, whose `AnswerDetails()` gives
the question name, the raw text and the rest of what all answers share.

## Variables and tags

Variables are named text values that live as long as the conversation. Read and write them freely;
the SDK works out what changed.

```go
c.Variables.Set("name", "Dana")
name := c.Variables.Value("name")         // "" when not set
name, ok := c.Variables.Get("name")       // ok is false when not set

c.Variables.SetWithOptions("card", number, botrunner.VariableOptions{Sensitive: true})    // kept out of transcripts
c.Variables.SetWithOptions("tier", "gold", botrunner.VariableOptions{ShareWithAgent: true}) // shown to a human agent on handoff

err := c.Variables.SetJSON("order", Order{ID: 42, Items: []string{"tea"}}) // stored as JSON
var order Order
err = c.Variables.JSON("order", &order)

c.Variables.SetInt("visits", 3)
visits, ok := c.Variables.Int("visits")   // also Float and Bool

c.Variables.Remove("scratch")

c.Tags.Add("billing")
```

Use `botrunner.VariablePlaceholder("name")` inside any text BotRunner speaks or sends to have the
variable's value filled in at that moment, and `botrunner.SecretPlaceholder("api-key")` for an
application secret.

Some settings are kept in the conversation too, as getter and setter pairs: `Language` /
`SetLanguage`, `TimeZone`, `Failures` (a counter for your own retry logic), `SaveCustomerHistory`,
`CustomerHistoryDetails`, `ParkConversation` and `ParkingMinutes`.

## Routing a larger bot

`Router` sends each turn to a function, so the bot does not become one long switch:

```go
router := botrunner.NewRouter().
	OnStart(greet).                                     // first turn of a conversation
	On("ask-name", handleName).                         // what follows the action named "ask-name"
	OnEvent(&botrunner.ConversationEnded{}, saveNotes). // an event type, whatever came before
	Otherwise(fallback)

http.Handle("/botrunner", bot.Handler(router))
```

Each function has the handler signature `func(ctx context.Context, c *botrunner.Conversation) error`.

## Languages

`c.Language()` is the language the bot speaks and listens in; it starts as `en-US` and is changed
with `c.SetLanguage`. Language codes are constants, e.g. `botrunner.LangSpanishMexico`;
`botrunner.LanguageCodes()` lists them all. To keep your wording per language, fill a
`MessageCatalog`, pass it as `Options.Messages`, and read it with `c.Text("greeting")`:

```go
messages := new(botrunner.MessageCatalog).
	Add("greeting", botrunner.LangEnglishUnitedStates, "Hello").
	Add("greeting", botrunner.LangSpanishMexico, "Hola")
```

## Who is on the other end

For web chat, email and text conversations, `c.Sender` describes the person. The identity members
(`ID`, `Name`, `Email`, `Phone`, `Attribute(...)`) are only filled in when `c.Sender.IsVerified()`
is true. Everything else there is supplied by the sender and proves nothing.

For calls, `c.UserNumber()` and `c.BotNumber()` are the two phone numbers.

## Handing off

```go
c.Say("hold", "Let me get someone for you.")
c.DialSkill("find-agent", "reception")
// next turn: *ConnectionMade -> c.Connect("bridge"), or *ConnectionMissed -> take a message
```

`EnterQueue` holds the caller in a call queue, `ConnectWithTranslation` bridges with live
translation, `TransferToBot` hands the caller to another of your bots, and `RecordMessage` takes a
voicemail.

## Language models

Hand part of the conversation to a language model by queueing an `LLMChat`. You describe the job
and the ways it can end; the model talks to the person and comes back with an `*LLMComplete` event.

```go
c.Add(&botrunner.LLMChat{
	Name: "book",
	Prompt: &botrunner.Prompt{
		Topic: "Book an appointment for the caller.",
		Tools: []botrunner.Tool{&botrunner.RequestInput{}},
		Outcomes: []botrunner.ExpectedOutcome{
			botrunner.ValuesOutcome("BOOKED", "Booked", "An appointment was agreed.",
				botrunner.Field{Name: "day", Description: "The day"},
				botrunner.Field{Name: "time", Description: "The time"}),
		},
	},
})

// later
case *botrunner.LLMComplete:
	if !event.Outcome.IsFailure() {
		day := event.Outcome.Values["day"]
	}
```

Add `FunctionCall` tools to let the model call your code: you receive `*LLMToolCalls` and reply with
`c.AnswerToolCalls(...)`. `LLMOnePass` runs the model once on a piece of text without talking to the
person, and `c.Analyze(...)` is a lighter way to classify or extract from text you already have.

## Secrets and files

Secrets and files attached to your application are listed in `c.SecretNames` and `c.Files`. Fetch
them with your bot's own application token:

```go
apiKey, err := c.Secret(ctx, applicationToken, "crm-key")
prompt, err := c.File(ctx, applicationToken, "prompts/support.json")
```

## Hosting without net/http

`bot.Process` does the same work with no web server, for a serverless function or anything else
that can receive an HTTP POST:

```go
result, err := bot.Process(ctx, authorizationHeader, requestBody, handler)
// reply with result.Status and, when not empty, result.Body as application/json
```

## Testing your bot

`botrunner.ParseConversation` builds a conversation from a webhook body without any network or
authentication, and `ResponseJSON` shows what would be sent back:

```go
body, _ := os.ReadFile("call-received.json")
c, err := botrunner.ParseConversation(body, nil)
if err != nil {
	t.Fatal(err)
}
if err := frontDesk(context.Background(), c); err != nil {
	t.Fatal(err)
}

actions := c.Actions()
if got := actions[len(actions)-1].ActionName(); got != "ask-name" {
	t.Fatalf("last action is %q", got)
}
```

Sample webhook bodies are in [`spec/fixtures`](../spec/fixtures).

## Security

Every call is refused with `401` unless it carries a valid, unexpired token issued for your account
and application. Serve the webhook over HTTPS. If one endpoint serves several bots, set
`Options.Authorize` to decide which account and application pairs to accept.
