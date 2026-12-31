package botrunner_test

import (
	"testing"
	"time"

	botrunner "code.veloquix.com/veloquix/botrunner-sdk/go"
)

// The same three scenarios are implemented in every language's SDK and must produce the same
// response JSON, which is what keeps the SDKs wire-compatible with each other.

const secondary = "00000000-0000-0000-0000-000000000003"

var testIdentity = &botrunner.ParseOptions{AccountID: "1001", ApplicationID: "app-1"}

func TestScenarioCallReceivedGreetsAndAsks(t *testing.T) {
	c := conversation(t, "requests/call-received.json", testIdentity)

	received, ok := c.Event.(*botrunner.CallReceived)
	if !ok {
		t.Fatalf("event is %T", c.Event)
	}
	equal(t, "", c.LastAction)
	equal(t, botrunner.ChannelPhone, c.Channel)
	equal(t, "+15551230001", c.UserNumber())
	equal(t, "+15559870000", c.BotNumber())
	equal(t, "en-US", c.Language())
	equal(t, true, c.SaveCustomerHistory())
	equal(t, "spring", received.SIPHeaders["X-Campaign"])
	equal(t, "1001", c.AccountID)
	equal(t, "app-1", c.ApplicationID)

	c.Variables.Set("greeted", "yes")
	c.Tags.Add("inbound")
	c.Add(&botrunner.Talk{
		Name: "greeting", Message: "Thanks for calling Dr. Seda.", SpokenMessage: "Thanks for calling Dr. say-duh.",
	})
	c.Ask("ask-reason", "How can we help?").
		AcceptMenu(botrunner.NewMenuOption("1", "appointment", "booking"), botrunner.NewMenuOption("2", "billing")).
		AllowHelp().
		AllowWait("Take your time.", "Are you still there?", 2*time.Minute).
		WithVoiceTimeouts(botrunner.VoiceTimeouts{Silence: 6 * time.Second, Pause: 800 * time.Millisecond})

	assertMatches(t, "responses/call-received.json", response(t, c))
}

func TestScenarioChatAnswerUpdatesVariablesAndTags(t *testing.T) {
	c := conversation(t, "requests/chat-answer.json", testIdentity)

	answer, ok := c.Event.(*botrunner.StringAnswerReceived)
	if !ok {
		t.Fatalf("event is %T", c.Event)
	}
	equal(t, "Dana", answer.Value)
	equal(t, "ask-name", answer.QuestionName)
	equal(t, "ask-name", c.LastAction)
	equal(t, botrunner.ChannelChat, c.Channel)
	equal(t, "es-MX", c.Language())
	equal(t, 2, c.Failures())
	equal(t, true, c.Variables.IsSensitive("pin"))
	equal(t, true, c.Variables.IsSharedWithAgent("customer.tier"))
	equal(t, true, c.Sender.IsVerified())
	equal(t, "Dana Reyes", c.Sender.Name())
	equal(t, "A-17", c.Sender.Attribute("accountId"))
	equal(t, "webchat", c.Sender.Channel())
	equal(t, "chat-123", c.Sender.Address())
	equal(t, "https://shop.example.test/help", c.Sender.PageURL())
	equal(t, 2, len(c.Transcript))
	equal(t, botrunner.SpeakerUser, c.Transcript[1].Speaker)
	equal(t, "Dana Reyes", c.CustomerHistory.Customer.Name)
	equal(t, "Asked about a late order.", c.CustomerHistory.Conversations[0].Summary)
	equal(t, []string{"crm-key"}, c.SecretNames)
	equal(t, []string{"prompts/support.json", "docs/returns.md"}, c.Files)
	equal(t, 2, c.Tags.Len())

	c.Variables.Set("name", answer.Value)
	c.Variables.Set("customer.tier", "platinum")
	c.Variables.SetWithOptions("card", "4111111111111111", botrunner.VariableOptions{Sensitive: true})
	c.Variables.SetInt("visits", 3)
	c.Variables.Remove("scratch")
	c.SetFailures(0)
	c.SetTimeZone("America/Chicago")
	c.SetParkConversation(true)
	c.SetParkingMinutes(30)
	c.SetCustomerHistoryDetails("asked about order 42")
	c.ExpectContacts("+15551230001", "dana@example.test", "code:123456")
	c.Tags.Add("returning")
	c.Tags.Add("vip")
	c.Tags.Remove("billing")

	c.Say("thanks", "Gracias, "+botrunner.VariablePlaceholder("name")+".")
	c.Ask("ask-topic", "¿En qué podemos ayudarte?").
		ShowChoices(botrunner.Choice{Value: "order", Label: "Mi pedido"}, botrunner.Choice{Value: "other", Label: "Otra cosa"}).
		AcceptNaturalLanguage(botrunner.NLPInput{
			Instructions: "Summarize what the customer wants in one sentence.",
			Intents: []botrunner.NLPIntent{
				{Name: "order", Description: "Asking about an order"},
				{Name: "other", Description: "Anything else"},
			},
			Entities: []botrunner.NLPEntity{
				{Name: "orderId", Description: "The order number", DataType: "integer", Required: true},
			},
		}).
		WithChatTimeouts(botrunner.TextTimeouts{Silence: botrunner.Ptr(time.Duration(0))})

	assertMatches(t, "responses/chat-answer.json", response(t, c))
}

func TestScenarioReadyEveryAction(t *testing.T) {
	c := conversation(t, "requests/ready.json", testIdentity)

	if _, ok := c.Event.(*botrunner.Ready); !ok {
		t.Fatalf("event is %T", c.Event)
	}
	equal(t, secondary, c.Secondary.ID)
	equal(t, true, c.Secondary.Channels.Phone.IsOutbound)

	audio := []byte{0, 1, 2, 3, 250, 251, 252, 253}

	c.Add(&botrunner.Talk{
		Name: "say", Message: "Hello.", ChannelType: botrunner.ChannelSMS, LanguageCode: "fr-FR",
		Voice: "voice-1", UsesSSML: true, ConnectionID: secondary,
	})
	c.Add(&botrunner.PlayAudio{Name: "play", Audio: audio, RepeatCount: 2})
	c.SendDTMF("keys", "1#")
	c.Add(&botrunner.SendSMS{Name: "text", Message: "Your code is 1234.", ToNumber: "+15550001111"})
	c.Add(&botrunner.NLPAnalysis{
		Name: "analyze", Text: "I want to cancel", Instructions: "Why are they calling?",
		Intents:   []botrunner.NLPIntent{{Name: "cancel", Description: "Wants to cancel"}},
		Entities:  []botrunner.NLPEntity{{Name: "reason", AllowedValues: []string{"price", "moving"}}},
		Sensitive: true,
	})
	c.Add(&botrunner.LLMChat{
		Name:               "chat",
		ChatName:           "booking",
		InitialMessage:     "I need an appointment",
		MaxRounds:          8,
		Sensitive:          true,
		AllowOmnichannel:   true,
		Voice:              "voice-2",
		Replacements:       []botrunner.Replacement{{Regex: `Dr\. Seda`, Value: "Dr. Seda"}},
		SpokenReplacements: []botrunner.Replacement{{Regex: "Seda", Value: "say-duh"}},
		Prompt: &botrunner.Prompt{
			Topic:                "Book an appointment for the caller.",
			Role:                 "A friendly scheduler.",
			Documentation:        &botrunner.Documentation{Text: "We are open 9 to 5 on weekdays."},
			MaxDuration:          time.Minute,
			MaxTotalRounds:       10,
			MaxInteractiveRounds: 4,
			Tools: []botrunner.Tool{
				&botrunner.RequestInput{},
				&botrunner.DocumentSearch{
					Name: "policies", Description: "Search office policies.", CollectionName: "policies",
					SearchTags: []string{"office"},
				},
				&botrunner.FunctionCall{
					Name:                "findSlots",
					Description:         "Finds open appointment slots.",
					Parameters:          []botrunner.TypedField{{Name: "day", Description: "The day to search", DataType: "string"}},
					ResponseDescription: "The open slots.",
					ResponseValues:      []botrunner.TypedField{{Name: "slots", Description: "Comma-separated times"}},
				},
			},
			Outcomes: []botrunner.ExpectedOutcome{
				botrunner.ValuesOutcome("BOOKED", "Booked", "An appointment was booked.",
					botrunner.Field{Name: "day", Description: "The day"}, botrunner.Field{Name: "time", Description: "The time"}),
				botrunner.TextOutcome("MESSAGE", "Message", "The caller left a message.", "The message, word for word."),
				botrunner.JSONOutcome("TICKET", "Ticket", "A ticket is needed.",
					botrunner.TypedField{Name: "priority", Description: "low or high"}),
				botrunner.JSONSchemaOutcome("RAW", "Raw", "Raw JSON.", `{"type":"object"}`),
			},
			Properties: []botrunner.Field{{Name: "callerName", Description: "Dana"}},
		},
	})
	c.Add(&botrunner.LLMOnePass{
		Name:  "one-pass",
		Input: "Tuesday at 3",
		Prompt: &botrunner.Prompt{
			Path:          "prompts/support.json",
			Documentation: &botrunner.Documentation{Path: "docs/returns.md"},
		},
	})
	c.AnswerToolCalls("tool-results", "booking",
		botrunner.ToolResult{Name: "findSlots", Values: map[string]string{"slots": "15:00,16:00"}},
		botrunner.ToolResult{Name: "lookup", Error: "not found"})
	c.Add(&botrunner.BackgroundListener{
		Name:          "listen",
		Triggers:      []botrunner.Trigger{&botrunner.KeywordTrigger{Name: "listen", Keywords: []string{"agent", "representative"}}},
		StopOnTrigger: true, DoNotInterrupt: true,
	})
	c.Add(&botrunner.BackgroundListener{
		Name:     "listen-key",
		Triggers: []botrunner.Trigger{&botrunner.KeyTrigger{Name: "zero", Key: "0"}},
	})
	c.StopListening("stop-listening", "listen")
	c.Add(&botrunner.DialConnection{
		Name: "dial", To: "+15554440002", Timeout: 20 * time.Second, PresentCallerNumber: true,
		SkipAnsweringMachineDetection: true,
	})
	c.Add(&botrunner.DialSkill{Name: "dial-skill", SkillName: "reception", Timeout: 25 * time.Second, UseQueue: true})
	c.ConnectCallToSkill("connect-call", "sales")
	c.Add(&botrunner.ConnectCall{
		Name: "connect-call-agent", To: botrunner.AgentDestination("00000000-0000-0000-0000-000000000080"),
		PoliteHangup: "Sorry, the caller hung up.", Timeout: 20 * time.Second,
	})
	c.ConnectCall("connect-call-location", botrunner.LocationDestination("00000000-0000-0000-0000-000000000081"))
	c.Add(&botrunner.OutboundDial{Name: "call-out", To: "+15551230001", From: "+15559870000", Timeout: 15 * time.Second})
	c.Add(&botrunner.Connect{Name: "connect", OnHangup: botrunner.CloseKeepAliveForUser})
	c.ConnectWithTranslation("connect-translated", "es-MX")
	c.Add(&botrunner.CloseConnection{Name: "close-agent", ConnectionID: secondary})
	c.Add(&botrunner.CloseChannel{Name: "close-sms", Channel: botrunner.ChannelSMS})
	c.Add(&botrunner.ClearAudio{Name: "clear"})
	c.Add(&botrunner.EnterQueue{
		Name:            "queue",
		QueueID:         "00000000-0000-0000-0000-000000000080",
		UpdateEvery:     botrunner.Ptr(30 * time.Second),
		OfferCallback:   true,
		CloseStrategy:   botrunner.CloseKeepAlive,
		CallbackPrompts: &botrunner.CallbackPrompts{Offer: "Want a callback in {minutes} minutes?"},
	})
	c.LeaveQueue("leave-queue")
	c.Add(&botrunner.RequestCallback{Name: "callback", Number: "+15551230001"})
	c.Add(&botrunner.TransferToBot{
		Name: "transfer", ApplicationID: "00000000-0000-0000-0000-000000000061", Reason: "billing question",
		Timeout: 10 * time.Second,
	})
	c.Add(&botrunner.RecordMessage{
		Name: "voicemail", SkillID: "00000000-0000-0000-0000-000000000099", MaxDuration: 90 * time.Second,
		LanguageCode: c.Language(),
	})

	question := c.AskWithAudio("ask-audio", audio)
	question.RepeatCount = 1
	question.
		AcceptNumber(botrunner.NumericInput{
			MinLength: 4, MaxLength: 6, AllowDecimal: true, Pattern: `^\d+$`, FinishKey: "#", Mode: botrunner.InputKeypad,
		}).
		AcceptText(botrunner.StringInput{MinLength: 1, MaxLength: 50, Mode: botrunner.InputVoice}).
		AcceptYesNo().
		AllowDontKnow().
		With(&botrunner.WebchatYesNoInput{YesLabel: "Sí", NoLabel: "No"}).
		ShowDatePicker(botrunner.WebchatDateInput{
			Minimum: botrunner.Date{Year: 2026, Month: time.January, Day: 1},
			Maximum: botrunner.Date{Year: 2026, Month: time.December, Day: 31},
		}).
		ShowTimePicker(botrunner.WebchatTimeInput{
			Minimum: botrunner.TimeOfDay{Hour: 9}, Maximum: botrunner.TimeOfDay{Hour: 17, Minute: 30},
			Step: 15 * time.Minute,
		}).
		ShowEmailField().
		ShowPhoneNumberField().
		ShowCallIn(botrunner.WebchatCallInInput{NumberToCall: "+15559870000", Instructions: "Keep this chat open."}).
		WithSMSTimeouts(botrunner.TextTimeouts{
			Silence: botrunner.Ptr(120 * time.Second), Pause: botrunner.Ptr(5 * time.Second),
		})
	c.End("goodbye")

	assertMatches(t, "responses/ready.json", response(t, c))
}

// The shortcut methods must produce exactly what the equivalent struct literals do.
func TestShortcutsUseTheDefaults(t *testing.T) {
	audio := []byte{1, 2}
	queue := "00000000-0000-0000-0000-000000000080"

	shortcuts := conversation(t, "requests/ready.json", nil)
	shortcuts.Say("a", "Hello.").PlayAudio("b", audio).SendSMS("c", "Hi").Analyze("d", "text", "Why?").
		Listen("e", "agent").Dial("f", "+15554440002").DialSkill("g", "reception").Connect("h").
		EnterQueue("i", queue).RequestCallback("j").TransferToBot("k", queue, "why").RecordMessage("l").
		ConnectCallToSkill("o", "sales").ConnectCall("p", botrunner.AgentDestination(queue)).End("m")
	shortcuts.Ask("n", "Well?").ShowYesNoButtons()

	literals := conversation(t, "requests/ready.json", nil)
	literals.Add(&botrunner.Talk{Name: "a", Message: "Hello."})
	literals.Add(&botrunner.PlayAudio{Name: "b", Audio: audio, ChannelType: botrunner.ChannelPhone})
	literals.Add(&botrunner.SendSMS{Name: "c", Message: "Hi"})
	literals.Add(&botrunner.NLPAnalysis{Name: "d", Text: "text", Instructions: "Why?"})
	literals.Add(&botrunner.BackgroundListener{
		Name: "e", Triggers: []botrunner.Trigger{&botrunner.KeywordTrigger{Name: "e", Keywords: []string{"agent"}}},
	})
	literals.Add(&botrunner.DialConnection{Name: "f", To: "+15554440002", Timeout: 30 * time.Second})
	literals.Add(&botrunner.DialSkill{Name: "g", SkillName: "reception", Timeout: 30 * time.Second})
	literals.Add(&botrunner.Connect{Name: "h", OnHangup: botrunner.CloseEndOnHangup})
	literals.Add(&botrunner.EnterQueue{
		Name: "i", QueueID: queue, UpdateEvery: botrunner.Ptr(time.Minute),
		GiveUpWhenNobodyOnShift: botrunner.Ptr(time.Minute), CloseStrategy: botrunner.CloseEndOnHangup,
	})
	literals.Add(&botrunner.RequestCallback{Name: "j"})
	literals.Add(&botrunner.TransferToBot{Name: "k", ApplicationID: queue, Reason: "why", Timeout: 20 * time.Second})
	literals.Add(&botrunner.RecordMessage{Name: "l", MaxDuration: 2 * time.Minute, LanguageCode: "en-US"})
	literals.Add(&botrunner.ConnectCall{Name: "o", SkillName: "sales", Timeout: 30 * time.Second})
	literals.Add(&botrunner.ConnectCall{Name: "p", To: "agent/" + queue, Timeout: 30 * time.Second})
	literals.Add(&botrunner.EndConversation{Name: "m"})
	question := &botrunner.AskQuestion{Message: "Well?"}
	question.Name = "n"
	question.With(&botrunner.WebchatYesNoInput{YesLabel: "Yes", NoLabel: "No"})
	literals.Add(question)

	equal(t, parseJSON(t, response(t, literals)), parseJSON(t, response(t, shortcuts)))
}
