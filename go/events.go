package botrunner

import (
	"bytes"
	"encoding/json"
	"strings"
	"time"
)

// Event is something that happened in the conversation: the reason BotRunner is calling your
// bot. Use a type switch on the concrete type (*CallReceived, *StringAnswerReceived, ...) to
// decide what to do next. An event this version of the SDK does not know is an *UnknownEvent.
type Event interface {
	// EventType returns BotRunner's name for the event, e.g. "CallReceived".
	EventType() string
	// EventConnectionID returns the connection the event happened on; empty when it is not tied
	// to one.
	EventConnectionID() string
	// EventChannel returns the channel the event happened on, or ChannelUnknown when it is not
	// tied to one.
	EventChannel() ChannelType

	isEvent()
}

// EventBase holds the fields every event has. It is embedded in each event type.
type EventBase struct {
	// Type is BotRunner's name for the event, e.g. "CallReceived".
	Type string `json:"type"`
	// ConnectionID is the connection the event happened on; empty when it is not tied to one.
	ConnectionID string `json:"connectionId"`
	// Channel is the channel the event happened on, when it is tied to one.
	Channel ChannelType `json:"channel"`
}

// EventType returns BotRunner's name for the event.
func (e *EventBase) EventType() string { return e.Type }

// EventConnectionID returns the connection the event happened on.
func (e *EventBase) EventConnectionID() string { return e.ConnectionID }

// EventChannel returns the channel the event happened on.
func (e *EventBase) EventChannel() ChannelType { return e.Channel }

func (e *EventBase) isEvent() {}

// UnknownEvent is an event this version of the SDK does not know. Upgrade the SDK to handle it
// by type.
type UnknownEvent struct {
	EventBase
	// Raw is the event exactly as BotRunner sent it.
	Raw json.RawMessage `json:"-"`
}

// Answer is implemented by every event that answers a question: the person answered, and the
// concrete type says how the answer was read.
type Answer interface {
	Event
	// AnswerDetails returns the fields every answer has.
	AnswerDetails() *AnswerBase
}

// AnswerBase holds the fields every answer has. It is embedded in each answer type.
type AnswerBase struct {
	EventBase
	// QuestionName is the name of the question this answers.
	QuestionName string `json:"questionName"`
	// RawText is what the person said or typed, before interpretation.
	RawText string `json:"rawText"`
	// ValidationFailures are the rules the answer broke; empty when it is fully valid.
	ValidationFailures []ValidationFailure `json:"validationFailures"`
	// UsedKeypad is true when the answer was keyed on the phone keypad rather than spoken.
	UsedKeypad bool      `json:"usedDTMF"`
	Timestamp  time.Time `json:"timestamp"`
}

// AnswerDetails returns the fields every answer has.
func (a *AnswerBase) AnswerDetails() *AnswerBase { return a }

// NumericAnswerReceived means a number was given.
type NumericAnswerReceived struct {
	AnswerBase
	// Value is the number exactly as given; read it with its Int64 or Float64 method.
	Value json.Number `json:"value"`
}

// StringAnswerReceived means free text was given.
type StringAnswerReceived struct {
	AnswerBase
	Value string `json:"value"`
}

// YesNoAnswerReceived means a yes or a no was given.
type YesNoAnswerReceived struct {
	AnswerBase
	Value bool `json:"value"`
}

// DTMFAnswerReceived means a menu option was chosen, by key or by saying one of its keywords.
type DTMFAnswerReceived struct {
	AnswerBase
	Key string `json:"key"`
}

// NLPAnswerReceived is the answer as interpreted by natural-language understanding.
type NLPAnswerReceived struct {
	AnswerBase
	// Judgment holds notes on how the answer was read.
	Judgment string `json:"judgment"`
	// Reply is the reply to the instructions you gave.
	Reply string `json:"answer"`
	// Intent is one of the intents you offered, or "none".
	Intent string `json:"intent"`
	// Entities are the extracted values by entity name; nested values are JSON text.
	Entities   map[string]string `json:"entities"`
	Confidence *NLPConfidence    `json:"confidence"`
}

// NLPConfidence is self-reported confidence; each member is "complete", "high", "medium", or
// "not".
type NLPConfidence struct {
	Intent   string `json:"intent"`
	Entities string `json:"entities"`
	Answer   string `json:"answer"`
}

// UserNeedsTime means the person asked for a moment before answering.
type UserNeedsTime struct{ AnswerBase }

// UserIsReady means the person is back after asking for a moment.
type UserIsReady struct{ AnswerBase }

// UserWantsHelp means the person asked for help with the question.
type UserWantsHelp struct{ AnswerBase }

// UserDoesntKnow means the person said they do not know the answer.
type UserDoesntKnow struct{ AnswerBase }

// InvalidAnswerReceived means the question got no usable answer; see Reason.
type InvalidAnswerReceived struct {
	EventBase
	QuestionName string        `json:"questionName"`
	RawText      string        `json:"rawText"`
	Reason       InvalidReason `json:"invalidType"`
	Timestamp    time.Time     `json:"timestamp"`
}

// CallReceived means a phone call arrived. Usually the first event of a conversation.
type CallReceived struct {
	EventBase
	// MayBeJunk is true when the call looks like spam or an autodialer.
	MayBeJunk  bool              `json:"mayBeJunk"`
	SIPHeaders map[string]string `json:"sipHeaders"`
	// TransferredFrom is set when another bot handed this caller over.
	TransferredFrom *BotTransferOrigin `json:"transferredFrom"`
}

// BotTransferOrigin is where a transferred caller came from.
type BotTransferOrigin struct {
	ApplicationID  string `json:"applicationId"`
	ConversationID string `json:"conversationId"`
	// Reason is the handing-off bot's reason, in its words.
	Reason     string `json:"reason"`
	CallerName string `json:"callerName"`
}

// OutboundCallStarted means a call the bot placed to the user was answered; the phone channel
// is live.
type OutboundCallStarted struct {
	EventBase
	Answerer Answerer `json:"answerer"`
}

// SMSReceived means a text message arrived that is not the answer to an open question.
type SMSReceived struct {
	EventBase
	Text string `json:"text"`
}

// MessageReceived means the person wrote on a channel the bot was not asking anything on. The
// channel is now part of the conversation, so the bot can reply there.
type MessageReceived struct {
	EventBase
	Text string `json:"text"`
}

// Ready means everything you sent has finished and nothing is waiting on the person.
type Ready struct{ EventBase }

// Stalled means a live phone call has nothing left to do. Reply with actions and the call
// continues; reply with none and BotRunner apologizes to the caller and hangs up.
type Stalled struct {
	EventBase
	IdleForSeconds int `json:"idleForSeconds"`
	MaxIdleSeconds int `json:"maxIdleSeconds"`
}

// NoAudioDetected means no audio was heard in the first seconds of the call; possibly an
// autodialer.
type NoAudioDetected struct{ EventBase }

// SystemFailure means BotRunner hit a failure and the conversation is about to end. Reply with
// a goodbye to have it played first; reply with nothing and the caller hears a stock apology.
type SystemFailure struct {
	EventBase
	Message string `json:"message"`
}

// ChannelClosed means one channel of the conversation closed; others may still be open.
type ChannelClosed struct{ EventBase }

// ConversationEnded means the conversation was brought to a close. Nothing more can be sent.
type ConversationEnded struct {
	EventBase
	// ByUser is true when the person ended it (hung up, closed the chat).
	ByUser bool `json:"byUser"`
	// ParkedUntil is set when the conversation is parked: until this time the same person can
	// resume it.
	ParkedUntil *time.Time `json:"parkedUntil"`
	// TransferredTo is set when it ended because the caller was handed to this other bot.
	TransferredTo string `json:"transferredTo"`
}

// ConversationAbandoned means the person went quiet for too long and BotRunner closed the
// conversation.
type ConversationAbandoned struct {
	EventBase
	LastInteraction time.Time `json:"lastInteraction"`
	IdleForSeconds  int       `json:"idleForSeconds"`
}

// ConversationResumed means a parked conversation is live again: the same person got back in
// touch. Variables, tags and the transcript are intact. Nothing is asked yet, so respond as you
// would to a new call or message.
type ConversationResumed struct {
	EventBase
	// Text is what they sent; empty for a call.
	Text             string    `json:"text"`
	EndedAt          time.Time `json:"endedAt"`
	ParkedForSeconds int       `json:"parkedForSeconds"`
}

// UserDisconnected means, on web chat, that the person's browser has been gone for a while. The
// conversation is still running; reply with nothing to wait for them, or end it.
type UserDisconnected struct {
	EventBase
	DisconnectedAt         time.Time `json:"disconnectedAt"`
	DisconnectedForSeconds int       `json:"disconnectedForSeconds"`
}

// UserReconnected means, on web chat, that the person came back after a UserDisconnected.
type UserReconnected struct {
	EventBase
	DisconnectedAt         time.Time `json:"disconnectedAt"`
	ReconnectedAt          time.Time `json:"reconnectedAt"`
	DisconnectedForSeconds int       `json:"disconnectedForSeconds"`
}

// MessageRecorded means a voicemail finished recording while the caller was still on the line.
type MessageRecorded struct {
	EventBase
	VoicemailID string `json:"voicemailId"`
	Seconds     int    `json:"seconds"`
	// Transcript is what was said, as best it could be read; may be empty.
	Transcript string `json:"transcript"`
}

// ConnectionMissed means a call the bot placed did not connect. The original caller is still
// with the bot.
type ConnectionMissed struct {
	EventBase
	Reason MissedReason `json:"reason"`
}

// ConnectionMade means a second party the bot dialed has answered. Bridge them with a Connect
// action.
type ConnectionMade struct {
	EventBase
	Answerer Answerer `json:"answerer"`
}

// ConnectionClosed means one side of the conversation hung up while the conversation was kept
// alive.
type ConnectionClosed struct{ EventBase }

// ConnectionsJoined means the two connections are now bridged and can hear each other.
type ConnectionsJoined struct{ EventBase }

// ConnectCallFinished says how a ConnectCall went. It is the only event the request produces,
// and it arrives once BotRunner has nothing left to do for it. ConnectionID is the connection of
// whoever answered when the outcome is [ConnectCallConnected], and empty otherwise.
type ConnectCallFinished struct {
	EventBase
	Outcome ConnectCallOutcome `json:"outcome"`
}

// TransferStarted means the caller is on their way to another bot. Nothing more can be said on
// this call; a ConversationEnded follows.
type TransferStarted struct {
	EventBase
	ApplicationID string `json:"applicationId"`
	Bridged       bool   `json:"bridged"`
}

// ListenerTriggered means a background listener heard one of its triggers.
type ListenerTriggered struct {
	EventBase
	ListenerName string `json:"listenerName"`
	TriggerName  string `json:"triggerName"`
	// Keyword is the keyword that matched, for a keyword trigger.
	Keyword string `json:"keyword"`
	// Key is the key pressed, for a keypad trigger.
	Key string `json:"key"`
	// Text is what the person said around the trigger.
	Text string `json:"text"`
	// InterruptedStep is true when the step that was running was cut short for this.
	InterruptedStep bool `json:"interruptedStep"`
}

// ListenerStopped means a background listener stopped on its own.
type ListenerStopped struct {
	EventBase
	ListenerName string `json:"listenerName"`
	Reason       string `json:"reason"`
	Failed       bool   `json:"failed"`
}

// UtteranceTranslated is one utterance relayed through live translation; sent only when you
// asked for them.
type UtteranceTranslated struct {
	EventBase
	SourceLanguage string `json:"sourceLanguage"`
	TargetLanguage string `json:"targetLanguage"`
	Text           string `json:"text"`
	Translation    string `json:"translation"`
}

// TranslationStopped means live translation stopped for the person on this connection. Both
// people still hear each other's own voice.
type TranslationStopped struct {
	EventBase
	Reason string `json:"reason"`
}

// QueueEntered means the caller is waiting in the queue. Start the hold audio.
type QueueEntered struct {
	EventBase
	QueueID string `json:"queueId"`
	EntryID string `json:"entryId"`
	// Position is the place in line, starting at 1.
	Position int `json:"position"`
	// EstimatedWaitSeconds is rounded up to the minute; 1200 means "more than 20 minutes".
	EstimatedWaitSeconds int `json:"estimatedWaitSeconds"`
	// NoAgents is true when nobody who serves the queue is on shift right now.
	NoAgents bool `json:"noAgents"`
	// CallbackOffered is true when the queue would rather call this person back; offer it with
	// a RequestCallback action.
	CallbackOffered bool `json:"callbackOffered"`
}

// QueueUpdate says where the caller stands in the queue now.
type QueueUpdate struct {
	EventBase
	QueueID              string `json:"queueId"`
	Position             int    `json:"position"`
	EstimatedWaitSeconds int    `json:"estimatedWaitSeconds"`
	NoAgents             bool   `json:"noAgents"`
	CallbackOffered      bool   `json:"callbackOffered"`
}

// QueueCallbackScheduled means the person will be called back and keeps their place in line.
// Unless OfferedByBotRunner is set, say goodbye and end the call.
type QueueCallbackScheduled struct {
	EventBase
	QueueID string `json:"queueId"`
	EntryID string `json:"entryId"`
	// Number is the number that will be rung.
	Number               string `json:"number"`
	Position             int    `json:"position"`
	EstimatedWaitSeconds int    `json:"estimatedWaitSeconds"`
	// OfferedByBotRunner is true when BotRunner made the offer itself and is already saying
	// goodbye; send no actions.
	OfferedByBotRunner bool `json:"offeredByBotRunner"`
}

// QueueCallbackRefused means the callback was not scheduled; the caller is still holding.
type QueueCallbackRefused struct {
	EventBase
	QueueID string               `json:"queueId"`
	Reason  QueueCallbackRefusal `json:"reason"`
	Detail  string               `json:"detail"`
}

// QueueCallbackAnswered means the person answered their callback and the conversation is live
// again. An agent is being found; QueueConnected or QueueLeft follows.
type QueueCallbackAnswered struct {
	EventBase
	QueueID string `json:"queueId"`
	EntryID string `json:"entryId"`
	// Attempt says which callback attempt reached them, starting at 1.
	Attempt int `json:"attempt"`
}

// QueueConnected means an agent answered and is talking to the caller.
type QueueConnected struct {
	EventBase
	QueueID string `json:"queueId"`
	AgentID string `json:"agentId"`
}

// QueueLeft means the wait ended without an agent. The caller is still on the line.
type QueueLeft struct {
	EventBase
	QueueID string          `json:"queueId"`
	Reason  QueueLeftReason `json:"reason"`
	Detail  string          `json:"detail"`
}

// LLMComplete means an LLM chat or one-pass run finished; see Outcome.
type LLMComplete struct {
	EventBase
	ChatName   string           `json:"chatName"`
	Outcome    *LLMOutcome      `json:"outcome"`
	Transcript []TranscriptLine `json:"transcript"`
}

// LLMOutcome is how an LLM chat finished: one of the outcome codes you declared, with whatever
// data that outcome carries, or a failure.
type LLMOutcome struct {
	Code string
	// Text is the text of a text outcome, or the reason for a failure.
	Text string
	// JSON is the JSON document of a JSON outcome.
	JSON string
	// Values are the named values of a values outcome; empty otherwise.
	Values map[string]string
}

// IsFailure is true when the model gave up or the chat could not be completed.
func (o *LLMOutcome) IsFailure() bool { return o.Code == llmFailureCode }

// UnmarshalJSON reads the outcome as BotRunner sends it.
func (o *LLMOutcome) UnmarshalJSON(data []byte) error {
	var wire struct {
		Code  string `json:"code"`
		Data  string `json:"data"`
		JSON  string `json:"json"`
		Pairs []struct {
			Key   *string `json:"key"`
			Value string  `json:"value"`
		} `json:"kvPs"`
	}
	if err := json.Unmarshal(data, &wire); err != nil {
		return err
	}

	*o = LLMOutcome{Code: wire.Code, Text: wire.Data, JSON: wire.JSON, Values: map[string]string{}}
	for _, pair := range wire.Pairs {
		if pair.Key != nil {
			o.Values[*pair.Key] = pair.Value
		}
	}
	return nil
}

// LLMToolCalls means the model wants your functions run before it continues. Run them and
// answer with an LLMToolResults action naming the same chat; the chat is paused until you do.
type LLMToolCalls struct {
	EventBase
	ChatName string     `json:"chatName"`
	Calls    []ToolCall `json:"calls"`
}

// ToolCall is one function the model wants run.
type ToolCall struct {
	Name string `json:"name"`
	// Parameters are the values the model chose, by parameter name.
	Parameters map[string]string `json:"parameters"`
}

// NLPAnalysisComplete is the result of an NLPAnalysis action. Members you did not ask for are
// empty.
type NLPAnalysisComplete struct {
	EventBase
	// Name is the name of the analysis this answers.
	Name     string `json:"name"`
	Judgment string `json:"judgment"`
	// Reply is the reply to the instructions you gave.
	Reply string `json:"answer"`
	// Intent is one of the intents you offered, or "none".
	Intent string `json:"intent"`
	// Entities are the extracted values by entity name; nested values are JSON text.
	Entities   map[string]string `json:"entities"`
	Confidence *NLPConfidence    `json:"confidence"`
	// Error is set when the analysis could not run.
	Error string `json:"error"`
}

// eventTypes maps BotRunner's event names, in lower case, to the type each is read into.
var eventTypes = map[string]func() Event{
	"numericanswerreceived":  func() Event { return new(NumericAnswerReceived) },
	"stringanswerreceived":   func() Event { return new(StringAnswerReceived) },
	"yesnoanswerreceived":    func() Event { return new(YesNoAnswerReceived) },
	"dtmfanswerreceived":     func() Event { return new(DTMFAnswerReceived) },
	"nlpanswerreceived":      func() Event { return new(NLPAnswerReceived) },
	"userneedstime":          func() Event { return new(UserNeedsTime) },
	"userisready":            func() Event { return new(UserIsReady) },
	"userwantshelp":          func() Event { return new(UserWantsHelp) },
	"userdoesntknow":         func() Event { return new(UserDoesntKnow) },
	"invalidanswerreceived":  func() Event { return new(InvalidAnswerReceived) },
	"callreceived":           func() Event { return new(CallReceived) },
	"outboundcallstarted":    func() Event { return new(OutboundCallStarted) },
	"smsreceived":            func() Event { return new(SMSReceived) },
	"messagereceived":        func() Event { return new(MessageReceived) },
	"ready":                  func() Event { return new(Ready) },
	"stalled":                func() Event { return new(Stalled) },
	"noaudiodetected":        func() Event { return new(NoAudioDetected) },
	"systemfailure":          func() Event { return new(SystemFailure) },
	"channelclosed":          func() Event { return new(ChannelClosed) },
	"conversationended":      func() Event { return new(ConversationEnded) },
	"conversationabandoned":  func() Event { return new(ConversationAbandoned) },
	"conversationresumed":    func() Event { return new(ConversationResumed) },
	"userdisconnected":       func() Event { return new(UserDisconnected) },
	"userreconnected":        func() Event { return new(UserReconnected) },
	"messagerecorded":        func() Event { return new(MessageRecorded) },
	"connectionmissed":       func() Event { return new(ConnectionMissed) },
	"connectionmade":         func() Event { return new(ConnectionMade) },
	"connectionclosed":       func() Event { return new(ConnectionClosed) },
	"connectionsjoined":      func() Event { return new(ConnectionsJoined) },
	"connectcallfinished":    func() Event { return new(ConnectCallFinished) },
	"transferstarted":        func() Event { return new(TransferStarted) },
	"listenertriggered":      func() Event { return new(ListenerTriggered) },
	"listenerstopped":        func() Event { return new(ListenerStopped) },
	"utterancetranslated":    func() Event { return new(UtteranceTranslated) },
	"translationstopped":     func() Event { return new(TranslationStopped) },
	"queueentered":           func() Event { return new(QueueEntered) },
	"queueupdate":            func() Event { return new(QueueUpdate) },
	"queuecallbackscheduled": func() Event { return new(QueueCallbackScheduled) },
	"queuecallbackrefused":   func() Event { return new(QueueCallbackRefused) },
	"queuecallbackanswered":  func() Event { return new(QueueCallbackAnswered) },
	"queueconnected":         func() Event { return new(QueueConnected) },
	"queueleft":              func() Event { return new(QueueLeft) },
	"llmcomplete":            func() Event { return new(LLMComplete) },
	"llmtoolcalls":           func() Event { return new(LLMToolCalls) },
	"nlpanalysiscomplete":    func() Event { return new(NLPAnalysisComplete) },
}

// decodeEvent reads the event BotRunner sent into its concrete type. A type this SDK does not
// know becomes an UnknownEvent so that a newer BotRunner never breaks an older bot.
func decodeEvent(data []byte) (Event, error) {
	data = bytes.TrimSpace(data)
	if len(data) == 0 || data[0] != '{' {
		return &UnknownEvent{}, nil
	}

	var peek struct {
		Type json.RawMessage `json:"type"`
	}
	if err := json.Unmarshal(data, &peek); err != nil {
		return nil, err
	}
	var name string
	_ = json.Unmarshal(peek.Type, &name)

	if create, known := eventTypes[strings.ToLower(name)]; known && name != "" {
		event := create()
		if err := json.Unmarshal(data, event); err != nil {
			return nil, err
		}
		return event, nil
	}

	unknown := &UnknownEvent{Raw: bytes.Clone(data)}
	unknown.Type = name
	// Whatever can be read of the shared fields is kept; the rest stays in Raw.
	var shared struct {
		ConnectionID json.RawMessage `json:"connectionId"`
		Channel      ChannelType     `json:"channel"`
	}
	if json.Unmarshal(data, &shared) == nil {
		_ = json.Unmarshal(shared.ConnectionID, &unknown.ConnectionID)
		unknown.Channel = shared.Channel
	}
	return unknown, nil
}
