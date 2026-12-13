# BotRunner SDK for Go

Handle Veloquix BotRunner webhooks with `net/http`. Requires Go 1.23 or later.

## Install

Run this from your Go module.

```sh
GOPROXY=https://code.veloquix.com/api/packages/Veloquix/go,https://proxy.golang.org,direct \
GONOSUMDB=code.veloquix.com \
  go get code.veloquix.com/veloquix/botrunner-sdk/go
```

## Receive a webhook

Set `BOTRUNNER_ACCOUNT_ID` and `BOTRUNNER_APPLICATION_ID` to your bot's IDs. This bot asks callers for their name and uses the answer.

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

func frontDesk(_ context.Context, c *botrunner.Conversation) error {
	switch event := c.Event.(type) {
	case *botrunner.CallReceived:
		c.Ask("ask-name", "Who am I speaking with?").AcceptText(botrunner.StringInput{})
	case *botrunner.StringAnswerReceived:
		if event.QuestionName == "ask-name" {
			c.Say("greeting", "Nice to meet you, "+event.Value+".")
			c.End("goodbye")
		}
	}
	return nil
}
```

Run the server and give Veloquix your public HTTPS webhook URL, such as `https://your-host/botrunner`. Call your bot to try it.

See the [Go guide](Guide.md) for more question types, conversation state, handoffs, and hosting options.
