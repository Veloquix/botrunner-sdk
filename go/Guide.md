# BotRunner guide for Go

Start with the [webhook example](README.md) and use these patterns in your handler. See [BotRunner concepts](../Concepts.md) for how turns work and what to trust in a request.

## Questions

`AcceptYesNo` produces a `*botrunner.YesNoAnswerReceived` event. Handle `*botrunner.InvalidAnswerReceived` to retry or take another path when BotRunner can't use the answer.

```go
c.Ask("confirm", "Is that right?").AcceptYesNo()
```

For web chat, you can also present a list of choices.

```go
c.Ask("pick", "Which order?").
	ShowChoices(botrunner.Choice{Value: "A-1", Label: "Tea set"}, botrunner.Choice{Value: "A-2", Label: "Mugs"})
```

## Conversation state

Variables and tags persist across turns. The SDK sends changes back with your reply.

```go
c.Variables.Set("name", "Dana")
c.Variables.SetWithOptions("tier", "gold", botrunner.VariableOptions{ShareWithAgent: true})
c.Tags.Add("billing")
```

Use `botrunner.VariableOptions{Sensitive: true}` for a sensitive variable. `botrunner.VariablePlaceholder("name")` inserts a variable into a message at runtime. To localize messages, set `Options.Messages` and use `c.Text("greeting")`.

## Routing turns

Register handlers by event, conversation start, or the name of the last action. The router uses the first match in that order, then the fallback.

```go
router := botrunner.NewRouter().
	OnStart(greet).
	On("ask-name", handleName).
	OnEvent(&botrunner.ConversationEnded{}, saveNotes).
	Otherwise(fallback)

http.Handle("/botrunner", bot.Handler(router))
```

## Handing off a call

```go
c.Say("hold", "Let me get someone for you.")
c.ConnectCallToSkill("to-reception", "reception")
```

BotRunner rings the skill's agents and locations, plays the caller a ring, and joins whoever answers. One `*botrunner.ConnectCallFinished` event follows, and its `Outcome` says how it went: `ConnectCallConnected`, `ConnectCallNoAnswer`, `ConnectCallRefused`, `ConnectCallUnavailable`, `ConnectCallClosed`, `ConnectCallNotFound` or `ConnectCallCallerHungUp`. No `Ready` arrives while the phone rings, and after `ConnectCallConnected` the next event is `ConversationEnded`, because either side hanging up ends the conversation.

To reach one agent or one of the account's locations, name it instead of a skill. A phone number works the same way.

```go
c.ConnectCall("to-pat", botrunner.AgentDestination(agentID))
c.ConnectCall("to-downtown", botrunner.LocationDestination(locationID))
```

A caller who hangs up while the phone rings stops the ring. To let it ring on and tell whoever answers, pass the words to say. `ConnectCallFinished` then arrives, as `ConnectCallCallerHungUp`, only after they have heard them and been hung up on.

```go
c.Add(&botrunner.ConnectCall{Name: "to-reception", SkillName: "reception", PoliteHangup: "Sorry, the caller hung up."})
```

`DialSkill` and `Dial` followed by `Connect` do the same work in three steps, for a bot that wants a queue, a word with the agent before the join, or its own rule for hang-ups. With those, handle `ConnectionMade` to connect the caller to the agent and `ConnectionMissed` to try another destination or take a message, and answer the `Ready` that arrives while the phone is still ringing with no actions.

## Language models

Queue `LLMChat` to let a model talk to the caller. Define named outcomes so your handler can decide what to do when it receives `*botrunner.LLMComplete`.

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
```

To let the model call your code, add a `FunctionCall` tool. Handle `*botrunner.LLMToolCalls` and return the results with `AnswerToolCalls`.

## Application secrets and files

Pass your bot's application token to retrieve an attached secret or file.

```go
apiKey, err := c.Secret(ctx, applicationToken, "crm-key")
prompt, err := c.File(ctx, applicationToken, "prompts/support.json")
```

## Hosting

`bot.Process` does the same work with no web server, for a serverless function or anything else
that can receive an HTTP POST.

```go
result, err := bot.Process(ctx, authorizationHeader, requestBody, handler)
// reply with result.Status and, when not empty, result.Body as application/json
```

For a webhook that serves multiple bots, use `Options.Authorize` to allow the account and application pairs you serve.

## Testing

Use a [sample request](../spec/fixtures) to exercise a handler locally.

```go
body, err := os.ReadFile("call-received.json")
if err != nil {
	t.Fatal(err)
}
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
