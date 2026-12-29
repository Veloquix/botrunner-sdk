package botrunner_test

import (
	"context"
	"fmt"
	"log"
	"net/http"
	"os"

	botrunner "code.veloquix.com/veloquix/botrunner-sdk/go"
)

// frontDesk greets a caller, asks for their name, and says goodbye.
func frontDesk(_ context.Context, c *botrunner.Conversation) error {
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

// The quick start: serve a bot over HTTP.
func Example() {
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

// Test a bot without any network or authentication by building the conversation from a
// webhook body.
func ExampleParseConversation() {
	body := []byte(`{
		"conversationId": "00000000-0000-0000-0000-000000000001",
		"currentChannels": {"phone": {"userNumber": "+15551230001", "botNumber": "+15559870000"}},
		"state": {"type": "CallReceived", "channel": "Phone"}
	}`)

	c, err := botrunner.ParseConversation(body, nil)
	if err != nil {
		log.Fatal(err)
	}
	if err := frontDesk(context.Background(), c); err != nil {
		log.Fatal(err)
	}

	for _, action := range c.Actions() {
		fmt.Println(action.ActionName())
	}
	// Output:
	// greeting
	// ask-name
}

// Start a call from your own code when no conversation is open.
func ExampleOutboundCalls() {
	calls, err := botrunner.NewOutboundCalls(botrunner.OutboundCallsOptions{
		AccountID:     os.Getenv("BOTRUNNER_ACCOUNT_ID"),
		ApplicationID: os.Getenv("BOTRUNNER_APPLICATION_ID"),
		ClientID:      os.Getenv("BOTRUNNER_CLIENT_ID"),
		ClientSecret:  os.Getenv("BOTRUNNER_CLIENT_SECRET"),
	})
	if err != nil {
		log.Fatal(err)
	}

	call, err := calls.Start(context.Background(), botrunner.OutboundCall{To: "+12145550100", From: "+12145550199"})
	if err != nil {
		log.Fatal(err)
	}
	fmt.Println(call.ConversationID)
}

// Route each turn to its own function instead of one long switch.
func ExampleRouter() {
	greet := func(_ context.Context, c *botrunner.Conversation) error {
		c.Ask("ask-name", "Who am I speaking with?").AcceptText(botrunner.StringInput{})
		return nil
	}
	handleName := func(_ context.Context, c *botrunner.Conversation) error {
		c.Say("thanks", "Nice to meet you.").End("goodbye")
		return nil
	}

	router := botrunner.NewRouter().
		OnStart(greet).
		On("ask-name", handleName).
		Otherwise(func(_ context.Context, c *botrunner.Conversation) error {
			c.End("goodbye")
			return nil
		})

	c, err := botrunner.ParseConversation([]byte(`{"state": {"type": "CallReceived", "channel": "Phone"},
		"currentChannels": {"phone": {}}}`), nil)
	if err != nil {
		log.Fatal(err)
	}
	if err := router.Handle(context.Background(), c); err != nil {
		log.Fatal(err)
	}
	fmt.Println(c.Actions()[0].ActionName())
	// Output: ask-name
}
