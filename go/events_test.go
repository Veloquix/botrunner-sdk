package botrunner_test

import (
	"encoding/json"
	"testing"
	"time"

	botrunner "code.veloquix.com/veloquix/botrunner-sdk/go"
)

func events(t *testing.T) []botrunner.Event {
	t.Helper()
	var raw []json.RawMessage
	if err := json.Unmarshal(readFixture(t, "events.json"), &raw); err != nil {
		t.Fatal(err)
	}

	all := make([]botrunner.Event, 0, len(raw))
	for _, item := range raw {
		event, err := botrunner.DecodeEvent(item)
		if err != nil {
			t.Fatalf("%s: %v", item, err)
		}
		all = append(all, event)
	}
	return all
}

func every[E botrunner.Event](t *testing.T) []E {
	t.Helper()
	var matches []E
	for _, event := range events(t) {
		if match, ok := event.(E); ok {
			matches = append(matches, match)
		}
	}
	if len(matches) == 0 {
		t.Fatalf("no %T among the events", *new(E))
	}
	return matches
}

func single[E botrunner.Event](t *testing.T) E {
	t.Helper()
	return every[E](t)[0]
}

func TestEveryKnownEventIsRecognized(t *testing.T) {
	all := events(t)

	equal(t, 49, len(all))
	equal(t, 1, len(every[*botrunner.UnknownEvent](t)))
	equal(t, 9, len(every[botrunner.Answer](t)))

	seen := map[string]bool{}
	for _, event := range all {
		if event.EventType() == "" {
			t.Fatalf("%T has no type", event)
		}
		seen[event.EventType()] = true
	}
	equal(t, 46, len(seen))
}

func TestUnknownEventKeepsWhatItCan(t *testing.T) {
	unknown := single[*botrunner.UnknownEvent](t)

	equal(t, "SomethingFromTheFuture", unknown.Type)
	equal(t, "SomethingFromTheFuture", unknown.EventType())
	equal(t, botrunner.ChannelChat, unknown.Channel)
	equal(t, botrunner.ChannelChat, unknown.EventChannel())
	equal(t, "00000000-0000-0000-0000-000000000002", unknown.ConnectionID)
	equal(t, "00000000-0000-0000-0000-000000000002", unknown.EventConnectionID())

	var raw map[string]any
	if err := json.Unmarshal(unknown.Raw, &raw); err != nil {
		t.Fatal(err)
	}
	equal(t, any(true), raw["shiny"])
}

func TestAnswersCarryTheirValues(t *testing.T) {
	number := single[*botrunner.NumericAnswerReceived](t)
	equal(t, "42.5", number.Value.String())
	if value, err := number.Value.Float64(); err != nil || value != 42.5 {
		t.Fatalf("value = %v, %v", value, err)
	}
	equal(t, true, number.UsedKeypad)
	equal(t, []botrunner.ValidationFailure{botrunner.ValidationAboveMaxLength}, number.ValidationFailures)
	equal(t, "q", number.QuestionName)
	equal(t, botrunner.ChannelPhone, number.Channel)
	if want := time.Date(2026, 6, 15, 14, 5, 0, 0, time.UTC); !number.Timestamp.Equal(want) {
		t.Fatalf("timestamp = %v", number.Timestamp)
	}
	equal(t, "q", botrunner.Answer(number).AnswerDetails().QuestionName)

	equal(t, "hello", single[*botrunner.StringAnswerReceived](t).Value)
	equal(t, true, single[*botrunner.YesNoAnswerReceived](t).Value)
	equal(t, "2", single[*botrunner.DTMFAnswerReceived](t).Key)
	equal(t, botrunner.InvalidSilence, single[*botrunner.InvalidAnswerReceived](t).Reason)

	nlp := single[*botrunner.NLPAnswerReceived](t)
	equal(t, "wants to cancel", nlp.Reply)
	equal(t, "cancel", nlp.Intent)
	equal(t, "42", nlp.Entities["orderId"])
	equal(t, "medium", nlp.Confidence.Answer)
}

func TestConversationEventsCarryTheirDetails(t *testing.T) {
	received := single[*botrunner.CallReceived](t)
	equal(t, true, received.MayBeJunk)
	equal(t, "1", received.SIPHeaders["X-A"])
	equal(t, "billing question", received.TransferredFrom.Reason)

	equal(t, botrunner.AnswererHuman, single[*botrunner.OutboundCallStarted](t).Answerer)
	equal(t, "hi", single[*botrunner.SMSReceived](t).Text)
	equal(t, botrunner.ChannelSMS, single[*botrunner.ChannelClosed](t).Channel)
	equal(t, 30, single[*botrunner.Stalled](t).MaxIdleSeconds)
	equal(t, botrunner.MissedClosed, single[*botrunner.ConnectionMissed](t).Reason)
	equal(t, "", single[*botrunner.ConnectionMissed](t).ConnectionID)
	equal(t, botrunner.AnswererNotChecked, single[*botrunner.ConnectionMade](t).Answerer)
	equal(t, botrunner.ConnectCallConnected, single[*botrunner.ConnectCallFinished](t).Outcome)
	equal(t, "00000000-0000-0000-0000-000000000003", single[*botrunner.ConnectCallFinished](t).ConnectionID)
	equal(t, "supervisor", single[*botrunner.ListenerTriggered](t).Keyword)
	equal(t, "hello", single[*botrunner.UtteranceTranslated](t).Translation)
	equal(t, 23, single[*botrunner.MessageRecorded](t).Seconds)

	ended := single[*botrunner.ConversationEnded](t)
	equal(t, true, ended.ByUser)
	if want := time.Date(2026, 6, 15, 14, 30, 0, 0, time.UTC); ended.ParkedUntil == nil || !ended.ParkedUntil.Equal(want) {
		t.Fatalf("parkedUntil = %v", ended.ParkedUntil)
	}
	equal(t, "00000000-0000-0000-0000-000000000061", ended.TransferredTo)
}

func TestQueueEventsCarryTheirDetails(t *testing.T) {
	entered := single[*botrunner.QueueEntered](t)
	equal(t, 3, entered.Position)
	equal(t, 240, entered.EstimatedWaitSeconds)
	equal(t, true, entered.CallbackOffered)

	equal(t, botrunner.RefusalInvalidNumber, single[*botrunner.QueueCallbackRefused](t).Reason)
	equal(t, botrunner.QueueLeftQueueFull, single[*botrunner.QueueLeft](t).Reason)
	equal(t, true, single[*botrunner.QueueCallbackScheduled](t).OfferedByBotRunner)
	equal(t, 2, single[*botrunner.QueueCallbackAnswered](t).Attempt)
	equal(t, "00000000-0000-0000-0000-000000000090", single[*botrunner.QueueConnected](t).AgentID)
}

func TestLLMOutcomesAreFlattened(t *testing.T) {
	completions := every[*botrunner.LLMComplete](t)
	equal(t, 4, len(completions))

	equal(t, "BOOKED", completions[0].Outcome.Code)
	equal(t, "Tuesday", completions[0].Outcome.Values["day"])
	equal(t, "15:00", completions[0].Outcome.Values["time"])
	equal(t, false, completions[0].Outcome.IsFailure())

	equal(t, true, completions[1].Outcome.IsFailure())
	equal(t, "timed out", completions[1].Outcome.Text)

	equal(t, `{"priority":"high"}`, completions[2].Outcome.JSON)
	equal(t, "DONE", completions[3].Outcome.Code)
	equal(t, 0, len(completions[3].Outcome.Values))

	equal(t, botrunner.SpeakerLLM, completions[0].Transcript[0].Speaker)
	equal(t, "booking", completions[0].Transcript[0].Chat)

	calls := single[*botrunner.LLMToolCalls](t)
	equal(t, "findSlots", calls.Calls[0].Name)
	equal(t, "Tuesday", calls.Calls[0].Parameters["day"])

	equal(t, "billing", single[*botrunner.NLPAnalysisComplete](t).Reply)
}

func TestUnknownEnumValuesDoNotBreakParsing(t *testing.T) {
	event, err := botrunner.DecodeEvent([]byte(`{"type":"ConnectionMissed","reason":"SolarFlare"}`))
	if err != nil {
		t.Fatal(err)
	}
	missed, ok := event.(*botrunner.ConnectionMissed)
	if !ok {
		t.Fatalf("event is %T", event)
	}
	equal(t, botrunner.MissedUnknown, missed.Reason)
}

func TestAConnectCallOutcomeThisSDKDoesNotKnowIsNeverReadAsConnected(t *testing.T) {
	event, err := botrunner.DecodeEvent([]byte(`{"type":"ConnectCallFinished","outcome":"SolarFlare"}`))
	if err != nil {
		t.Fatal(err)
	}
	finished, ok := event.(*botrunner.ConnectCallFinished)
	if !ok {
		t.Fatalf("event is %T", event)
	}
	equal(t, botrunner.ConnectCallUnknown, finished.Outcome)
	equal(t, "", finished.ConnectionID)

	for body, want := range map[string]botrunner.ConnectCallOutcome{
		`{"type":"ConnectCallFinished","outcome":0}`:              botrunner.ConnectCallUnknown,
		`{"type":"ConnectCallFinished","outcome":1}`:              botrunner.ConnectCallConnected,
		`{"type":"ConnectCallFinished","outcome":2}`:              botrunner.ConnectCallNoAnswer,
		`{"type":"ConnectCallFinished","outcome":3}`:              botrunner.ConnectCallRefused,
		`{"type":"ConnectCallFinished","outcome":4}`:              botrunner.ConnectCallUnavailable,
		`{"type":"ConnectCallFinished","outcome":5}`:              botrunner.ConnectCallClosed,
		`{"type":"ConnectCallFinished","outcome":6}`:              botrunner.ConnectCallNotFound,
		`{"type":"ConnectCallFinished","outcome":7}`:              botrunner.ConnectCallCallerHungUp,
		`{"type":"ConnectCallFinished","outcome":8}`:              botrunner.ConnectCallUnknown,
		`{"type":"ConnectCallFinished","outcome":"callerhungup"}`: botrunner.ConnectCallCallerHungUp,
		`{"type":"ConnectCallFinished"}`:                          botrunner.ConnectCallUnknown,
	} {
		event, err := botrunner.DecodeEvent([]byte(body))
		if err != nil {
			t.Fatalf("%s: %v", body, err)
		}
		equal(t, want, event.(*botrunner.ConnectCallFinished).Outcome)
	}
}

func TestEventTypeIsFoundWhereverItIs(t *testing.T) {
	for body, want := range map[string]string{
		`{"text":"hi","channel":"sms","TYPE":"smsreceived"}`: "*botrunner.SMSReceived",
		`{"reason":2,"type":"ConnectionMissed"}`:             "*botrunner.ConnectionMissed",
		`{"type":7,"channel":"Chat"}`:                        "*botrunner.UnknownEvent",
		`{"connectionId":7,"type":"Later"}`:                  "*botrunner.UnknownEvent",
		`{}`:                                                 "*botrunner.UnknownEvent",
		`null`:                                               "*botrunner.UnknownEvent",
	} {
		event, err := botrunner.DecodeEvent([]byte(body))
		if err != nil {
			t.Fatalf("%s: %v", body, err)
		}
		equal(t, want, typeName(event))
	}

	event, _ := botrunner.DecodeEvent([]byte(`{"text":"hi","channel":"sms","TYPE":"smsreceived"}`))
	equal(t, botrunner.ChannelSMS, event.EventChannel())
	event, _ = botrunner.DecodeEvent([]byte(`{"reason":2,"type":"ConnectionMissed"}`))
	equal(t, botrunner.MissedBusy, event.(*botrunner.ConnectionMissed).Reason)
}
