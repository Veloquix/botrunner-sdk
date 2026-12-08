// Package botrunner is the SDK for building voice, text and web chat bots on the Veloquix
// BotRunner platform.
//
// BotRunner runs the conversation: it answers the call, speaks, listens, and sends messages.
// Your bot decides what happens next. Every time something happens (a call arrives, the caller
// answers a question, a chat message comes in) BotRunner POSTs to your webhook, and you reply
// with what to do. This package receives those calls, checks they really come from BotRunner,
// and gives you a [Conversation] to work with.
//
//	bot, err := botrunner.New(botrunner.Options{
//		AccountID:     os.Getenv("BOTRUNNER_ACCOUNT_ID"),
//		ApplicationID: os.Getenv("BOTRUNNER_APPLICATION_ID"),
//	})
//	if err != nil {
//		log.Fatal(err)
//	}
//
//	frontDesk := func(ctx context.Context, c *botrunner.Conversation) error {
//		switch event := c.Event.(type) {
//		case *botrunner.CallReceived:
//			c.Say("greeting", "Thanks for calling.")
//			c.Ask("ask-name", "Who am I speaking with?").AcceptText(botrunner.StringInput{})
//		case *botrunner.StringAnswerReceived:
//			c.Variables.Set("name", event.Value)
//			c.Say("thanks", "Nice to meet you, "+event.Value+".")
//			c.End("goodbye")
//		}
//		return nil
//	}
//
//	http.Handle("/botrunner", bot.Handler(botrunner.HandlerFunc(frontDesk)))
//	log.Fatal(http.ListenAndServe(":8080", nil))
//
// A turn works like this: BotRunner calls your [Handler] with a conversation; its Event says
// what happened and its LastAction names the action the event relates to, which is why every
// action you queue takes a name. You queue actions ([Conversation.Say], [Conversation.Ask],
// [Conversation.End], [Conversation.Add], ...), and they run in order once your handler
// returns. Anything you changed in the conversation's Variables or Tags is saved with it.
package botrunner

//go:generate go run gen_languages.go
