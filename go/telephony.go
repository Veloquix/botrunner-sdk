package botrunner

import (
	"encoding/json"
	"time"
)

// BackgroundListener listens in the background on a call while other things happen, and sends
// a ListenerTriggered event when a trigger matches. A listener lives until stopped, until it
// fires with StopOnTrigger set, or until the connection ends. Whatever is running on the
// connection is cut short when a trigger fires, unless DoNotInterrupt is set.
type BackgroundListener struct {
	Name         string
	ConnectionID string
	// LanguageCode is the language of the speech to recognize; defaults to the conversation's
	// language.
	LanguageCode  string
	Triggers      []Trigger
	StopOnTrigger bool
	// DoNotInterrupt lets whatever is running on the connection finish when a trigger fires.
	DoNotInterrupt bool
}

// ActionName returns the action's name.
func (a *BackgroundListener) ActionName() string { return a.Name }

func (a *BackgroundListener) missing() string { return "" }

// MarshalJSON writes the action as BotRunner expects it.
func (a *BackgroundListener) MarshalJSON() ([]byte, error) {
	return json.Marshal(struct {
		Type                 string    `json:"type"`
		LanguageCode         string    `json:"languageCode,omitempty"`
		Triggers             []Trigger `json:"triggers"`
		StopOnTrigger        bool      `json:"stopListeningOnTrigger"`
		InterruptCurrentStep bool      `json:"interruptCurrentStep"`
		ConnectionID         string    `json:"connectionId"`
		Name                 string    `json:"name,omitempty"`
	}{
		Type: "BackgroundListener", LanguageCode: a.LanguageCode, Triggers: list(a.Triggers),
		StopOnTrigger: a.StopOnTrigger, InterruptCurrentStep: !a.DoNotInterrupt,
		ConnectionID: idOrZero(a.ConnectionID), Name: a.Name,
	})
}

// StopListener stops one background listener by name, or all of them when no name is given.
type StopListener struct {
	Name         string
	ConnectionID string
	ListenerName string
}

// ActionName returns the action's name.
func (a *StopListener) ActionName() string { return a.Name }

func (a *StopListener) missing() string { return "" }

// MarshalJSON writes the action as BotRunner expects it.
func (a *StopListener) MarshalJSON() ([]byte, error) {
	return json.Marshal(struct {
		Type         string `json:"type"`
		ListenerName string `json:"listenerName"`
		ConnectionID string `json:"connectionId"`
		Name         string `json:"name,omitempty"`
	}{Type: "StopListener", ListenerName: a.ListenerName, ConnectionID: idOrZero(a.ConnectionID), Name: a.Name})
}

// Trigger is what a background listener waits for: *KeywordTrigger or *KeyTrigger.
type Trigger interface {
	isTrigger()
}

// KeywordTrigger fires when any of the keywords is heard as a whole word or phrase.
type KeywordTrigger struct {
	Name     string
	Keywords []string
}

func (*KeywordTrigger) isTrigger() {}

// MarshalJSON writes the trigger as BotRunner expects it.
func (t *KeywordTrigger) MarshalJSON() ([]byte, error) {
	return json.Marshal(struct {
		Type     string   `json:"type"`
		Keywords []string `json:"keywords"`
		Name     string   `json:"name,omitempty"`
	}{Type: "KeywordTrigger", Keywords: list(t.Keywords), Name: t.Name})
}

// KeyTrigger fires when the person presses the phone key.
type KeyTrigger struct {
	Name string
	Key  string
}

func (*KeyTrigger) isTrigger() {}

// MarshalJSON writes the trigger as BotRunner expects it.
func (t *KeyTrigger) MarshalJSON() ([]byte, error) {
	return json.Marshal(struct {
		Type string `json:"type"`
		Key  string `json:"key,omitempty"`
		Name string `json:"name,omitempty"`
	}{Type: "DTMFTrigger", Key: t.Key, Name: t.Name})
}

// DialConnection calls a second party while the original caller stays with the bot. A
// ConnectionMade or ConnectionMissed event follows; bridge the two with [Connect]. Whether a
// person or a machine answered is checked before the call is reported as made, unless
// SkipAnsweringMachineDetection is set.
type DialConnection struct {
	Name string
	// To is the number to call.
	To string
	// PresentCallerNumber shows the original caller's number as the caller ID instead of the
	// bot's.
	PresentCallerNumber bool
	// Timeout is how long to ring, in whole seconds; keep it short enough to stay out of
	// voicemail. Zero means 30 seconds.
	Timeout time.Duration
	// SkipAnsweringMachineDetection reports the call as made as soon as it is answered.
	SkipAnsweringMachineDetection bool
}

// ActionName returns the action's name.
func (a *DialConnection) ActionName() string { return a.Name }

func (a *DialConnection) missing() string { return "" }

// MarshalJSON writes the action as BotRunner expects it.
func (a *DialConnection) MarshalJSON() ([]byte, error) {
	return json.Marshal(struct {
		Type                string `json:"type"`
		To                  string `json:"to,omitempty"`
		PresentCallerNumber bool   `json:"asOtherConnection"`
		Timeout             int    `json:"timeout"`
		UseAMD              bool   `json:"useAMD"`
		Name                string `json:"name,omitempty"`
	}{
		Type: "DialConnection", To: a.To, PresentCallerNumber: a.PresentCallerNumber,
		Timeout: seconds(a.Timeout, 30), UseAMD: !a.SkipAnsweringMachineDetection, Name: a.Name,
	})
}

// DialSkill rings every available agent holding a skill and takes the first to answer. Name the
// skill by id or by name. A ConnectionMade or ConnectionMissed event follows, or the queue
// events when UseQueue is set and the skill has a queue. The agent sees the original caller's
// number unless HideCallerNumber is set.
type DialSkill struct {
	Name    string
	SkillID string
	// SkillName is the skill's name, matched without regard to case. Ignored when the id is set.
	SkillName string
	// Timeout is how long to ring, in whole seconds; zero means 30 seconds.
	Timeout time.Duration
	// HideCallerNumber shows the bot's number to the agent instead of the original caller's.
	HideCallerNumber bool
	// UseQueue has the caller wait in the skill's queue when it has one.
	UseQueue bool
}

// ActionName returns the action's name.
func (a *DialSkill) ActionName() string { return a.Name }

func (a *DialSkill) missing() string { return "" }

// MarshalJSON writes the action as BotRunner expects it.
func (a *DialSkill) MarshalJSON() ([]byte, error) {
	return json.Marshal(struct {
		Type                string `json:"type"`
		SkillID             string `json:"skillIdentifier"`
		SkillName           string `json:"skillName,omitempty"`
		Timeout             int    `json:"timeout"`
		PresentCallerNumber bool   `json:"asOtherConnection"`
		UseQueue            bool   `json:"useQueue"`
		Name                string `json:"name,omitempty"`
	}{
		Type: "DialSkill", SkillID: idOrZero(a.SkillID), SkillName: a.SkillName, Timeout: seconds(a.Timeout, 30),
		PresentCallerNumber: !a.HideCallerNumber, UseQueue: a.UseQueue, Name: a.Name,
	})
}

// ConnectCall puts the caller through to someone in one request. BotRunner rings them, plays the
// caller a ring while it does, joins the two when someone answers, and sends a single
// ConnectCallFinished event saying how it went. No Ready, ConnectionMade or ConnectionsJoined
// event arrives while it runs, and once the two are joined either of them hanging up ends the
// conversation. Ring a skill by name or id, or one destination with To.
type ConnectCall struct {
	Name    string
	SkillID string
	// SkillName is the skill to ring, matched without regard to case. Ignored when the id is set.
	SkillName string
	// To is one destination, when no skill is named: an agent ([AgentDestination]), one of the
	// account's locations ([LocationDestination]), or a phone number. An agent sees the caller's
	// number; a location or a number sees the number the caller dialed.
	To string
	// Timeout is how long to ring, in whole seconds; zero means 30 seconds. An agent's app can
	// take 15 seconds to wake before it rings.
	Timeout time.Duration
	// PoliteHangup is what to say to whoever answers after the caller has hung up. Left empty, a
	// caller hanging up stops the ring. Set, the ring carries on: whoever answers hears this and
	// is hung up on, and only then does ConnectCallFinished arrive, as [ConnectCallCallerHungUp].
	PoliteHangup string
}

// ActionName returns the action's name.
func (a *ConnectCall) ActionName() string { return a.Name }

func (a *ConnectCall) missing() string { return "" }

// MarshalJSON writes the action as BotRunner expects it.
func (a *ConnectCall) MarshalJSON() ([]byte, error) {
	return json.Marshal(struct {
		Type         string `json:"type"`
		SkillName    string `json:"skillName,omitempty"`
		SkillID      string `json:"skillIdentifier"`
		To           string `json:"to,omitempty"`
		Timeout      int    `json:"timeout"`
		PoliteHangup string `json:"politeHangup,omitempty"`
		Name         string `json:"name,omitempty"`
	}{
		Type: "ConnectCall", SkillName: a.SkillName, SkillID: idOrZero(a.SkillID), To: a.To,
		Timeout: seconds(a.Timeout, 30), PoliteHangup: a.PoliteHangup, Name: a.Name,
	})
}

// AgentDestination returns the [ConnectCall] To that rings one agent's app, whatever their
// presence says.
func AgentDestination(agentID string) string { return "agent/" + agentID }

// LocationDestination returns the [ConnectCall] To that calls one of the account's locations at
// its verified number.
func LocationDestination(locationID string) string { return "location/" + locationID }

// OutboundDial calls the person the bot is already talking to on another channel, such as from
// a web chat. An OutboundCallStarted or ConnectionMissed event follows. Outbound calling must
// be enabled for the application.
type OutboundDial struct {
	Name         string
	ConnectionID string
	// To is the number to call, in E.164 form.
	To string
	// From is the caller ID: one of the bot's own voice numbers, in E.164 form.
	From string
	// Timeout is how long to ring, in whole seconds; zero means 30 seconds.
	Timeout time.Duration
	// SkipAnsweringMachineDetection reports the call as started as soon as it is answered.
	SkipAnsweringMachineDetection bool
}

// ActionName returns the action's name.
func (a *OutboundDial) ActionName() string { return a.Name }

func (a *OutboundDial) missing() string { return "" }

// MarshalJSON writes the action as BotRunner expects it.
func (a *OutboundDial) MarshalJSON() ([]byte, error) {
	return json.Marshal(struct {
		Type         string `json:"type"`
		To           string `json:"to,omitempty"`
		From         string `json:"from,omitempty"`
		Timeout      int    `json:"timeout"`
		UseAMD       bool   `json:"useAMD"`
		ConnectionID string `json:"connectionId"`
		Name         string `json:"name,omitempty"`
	}{
		Type: "OutboundDial", To: a.To, From: a.From, Timeout: seconds(a.Timeout, 30),
		UseAMD: !a.SkipAnsweringMachineDetection, ConnectionID: idOrZero(a.ConnectionID), Name: a.Name,
	})
}

// Connect bridges the conversation's two connections so the people on them can talk: a plain
// transfer in which the two hear each other directly, or live translation when Translation is
// set.
type Connect struct {
	Name string
	// Translation turns the bridge into a live translation between the two people.
	Translation *TranslationStrategy
	// OnHangup is what happens when one side hangs up; the zero value ends the conversation.
	OnHangup CloseStrategy
}

// ActionName returns the action's name.
func (a *Connect) ActionName() string { return a.Name }

func (a *Connect) missing() string { return "" }

// MarshalJSON writes the action as BotRunner expects it.
func (a *Connect) MarshalJSON() ([]byte, error) {
	var strategy any = struct {
		Type string `json:"type"`
	}{Type: "TransferConversationStrategy"}
	if a.Translation != nil {
		strategy = a.Translation
	}
	return json.Marshal(struct {
		Type     string        `json:"type"`
		Strategy any           `json:"conversationStrategy"`
		OnHangup CloseStrategy `json:"strategy"`
		Name     string        `json:"name,omitempty"`
	}{Type: "Connect", Strategy: strategy, OnHangup: a.OnHangup, Name: a.Name})
}

// TranslationStrategy bridges two connections so that each person hears the other translated
// into their own language, with the original voice kept quietly underneath. Phone calls only.
type TranslationStrategy struct {
	// UserLanguage is the caller's language; defaults to the conversation's language.
	UserLanguage string
	// AgentLanguage is the agent's language. Required.
	AgentLanguage string
	// UserVoice is the voice that speaks to the caller; defaults by language.
	UserVoice string
	// AgentVoice is the voice that speaks to the agent; defaults by language.
	AgentVoice string
	// OriginalVoiceLevel is how loud the original voice is under the translation, from 0
	// (muted) to 1; nil means 0.2.
	OriginalVoiceLevel *float64
	// ReportUtterances also sends an UtteranceTranslated event for every relayed utterance.
	ReportUtterances bool
	// MaxWordsPerBatch translates once this many words have been heard instead of waiting for
	// a pause; zero waits, nil means 14.
	MaxWordsPerBatch *int
	// Sensitive is set when the call may involve sensitive information.
	Sensitive bool
}

// MarshalJSON writes the strategy as BotRunner expects it.
func (s *TranslationStrategy) MarshalJSON() ([]byte, error) {
	level, words := 0.2, 14
	if s.OriginalVoiceLevel != nil {
		level = *s.OriginalVoiceLevel
	}
	if s.MaxWordsPerBatch != nil {
		words = *s.MaxWordsPerBatch
	}
	return json.Marshal(struct {
		Type               string  `json:"type"`
		UserLanguage       string  `json:"userLanguage,omitempty"`
		AgentLanguage      string  `json:"agentLanguage,omitempty"`
		UserVoice          string  `json:"userVoice,omitempty"`
		AgentVoice         string  `json:"agentVoice,omitempty"`
		OriginalVoiceLevel float64 `json:"originalVoiceLevel"`
		ReportUtterances   bool    `json:"reportUtterances"`
		MaxWordsPerBatch   int     `json:"maxWordsPerBatch"`
		Sensitive          bool    `json:"sensitive"`
	}{
		Type: "TranslationConversationStrategy", UserLanguage: s.UserLanguage, AgentLanguage: s.AgentLanguage,
		UserVoice: s.UserVoice, AgentVoice: s.AgentVoice, OriginalVoiceLevel: level,
		ReportUtterances: s.ReportUtterances, MaxWordsPerBatch: words, Sensitive: s.Sensitive,
	})
}

// CloseConnection hangs up one connection and keeps the conversation going on the other.
type CloseConnection struct {
	Name         string
	ConnectionID string
}

// ActionName returns the action's name.
func (a *CloseConnection) ActionName() string { return a.Name }

func (a *CloseConnection) missing() string { return "" }

// MarshalJSON writes the action as BotRunner expects it.
func (a *CloseConnection) MarshalJSON() ([]byte, error) {
	return marshalConnectionAction("CloseConnection", a.ConnectionID, a.Name)
}

// TransferToBot hands the caller to another of your bots and ends this bot's part in the call.
// A TransferStarted event follows, or ConnectionMissed when the other bot could not be reached.
// Phone calls only.
type TransferToBot struct {
	Name string
	// ApplicationID is the application id of the bot to hand the caller to.
	ApplicationID string
	// Reason says why, in a few words; the other bot sees it.
	Reason string
	// Timeout is in whole seconds; zero means 20 seconds.
	Timeout time.Duration
}

// ActionName returns the action's name.
func (a *TransferToBot) ActionName() string { return a.Name }

func (a *TransferToBot) missing() string { return "" }

// MarshalJSON writes the action as BotRunner expects it.
func (a *TransferToBot) MarshalJSON() ([]byte, error) {
	return json.Marshal(struct {
		Type          string `json:"type"`
		ApplicationID string `json:"applicationId"`
		Reason        string `json:"reason,omitempty"`
		Timeout       int    `json:"timeout"`
		Name          string `json:"name,omitempty"`
	}{
		Type: "TransferToBot", ApplicationID: idOrZero(a.ApplicationID), Reason: a.Reason,
		Timeout: seconds(a.Timeout, 20), Name: a.Name,
	})
}

// EnterQueue puts the caller in a call queue and holds them there. QueueEntered follows
// straight away, QueueUpdate on your cadence, then QueueConnected when an agent answers or
// QueueLeft when the wait ends without one. Play hold audio or say something on each update.
type EnterQueue struct {
	Name    string
	QueueID string
	// UpdateEvery is the time between QueueUpdate events, in whole seconds; zero for none, nil
	// means 60 seconds.
	UpdateEvery *time.Duration
	// GiveUpWhenNobodyOnShift leaves the queue once nobody has been on shift to serve it for
	// this long, in whole seconds; nil means 60 seconds.
	GiveUpWhenNobodyOnShift *time.Duration
	// CloseStrategy is what happens when one side hangs up after the agent is connected; the
	// zero value ends the conversation.
	CloseStrategy CloseStrategy
	// OfferCallback lets BotRunner offer the caller a callback itself when the queue has one to
	// offer, and handle the whole exchange. You then only hear about it through a
	// QueueCallbackScheduled event.
	OfferCallback bool
	// CallbackPrompts rewords BotRunner's callback offer; only used with OfferCallback.
	CallbackPrompts *CallbackPrompts
}

// ActionName returns the action's name.
func (a *EnterQueue) ActionName() string { return a.Name }

func (a *EnterQueue) missing() string { return "" }

// MarshalJSON writes the action as BotRunner expects it.
func (a *EnterQueue) MarshalJSON() ([]byte, error) {
	updateEvery, giveUp := 60, 60
	if a.UpdateEvery != nil {
		updateEvery = int(*a.UpdateEvery / time.Second)
	}
	if a.GiveUpWhenNobodyOnShift != nil {
		giveUp = int(*a.GiveUpWhenNobodyOnShift / time.Second)
	}
	return json.Marshal(struct {
		Type            string           `json:"type"`
		QueueID         string           `json:"queueId"`
		UpdateEvery     int              `json:"updateEverySeconds"`
		GiveUp          int              `json:"giveUpWhenNobodyOnShiftSeconds"`
		CloseStrategy   CloseStrategy    `json:"closeStrategy"`
		OfferCallback   bool             `json:"offerCallback"`
		CallbackPrompts *CallbackPrompts `json:"callbackPrompts,omitempty"`
		Name            string           `json:"name,omitempty"`
	}{
		Type: "EnterQueue", QueueID: idOrZero(a.QueueID), UpdateEvery: updateEvery, GiveUp: giveUp,
		CloseStrategy: a.CloseStrategy, OfferCallback: a.OfferCallback, CallbackPrompts: a.CallbackPrompts,
		Name: a.Name,
	})
}

// CallbackPrompts is the wording of BotRunner's own callback offer. Empty members keep the
// defaults. {minutes} is replaced with the estimated wait and {number} with the callback number.
type CallbackPrompts struct {
	// Offer asks whether the caller would like a callback.
	Offer string `json:"offer,omitempty"`
	// ConfirmNumber asks whether the number they are calling from is the right one.
	ConfirmNumber string `json:"confirmNumber,omitempty"`
	// EnterNumber asks which number to call back.
	EnterNumber string `json:"enterNumber,omitempty"`
	// Scheduled is said before hanging up once the callback is scheduled.
	Scheduled string `json:"scheduled,omitempty"`
	// StayOnTheLine is said after a no or no usable answer.
	StayOnTheLine string `json:"stayOnTheLine,omitempty"`
	// Unavailable is said when a callback turns out not to be available.
	Unavailable string `json:"unavailable,omitempty"`
	// Connecting is said when the person answers the callback.
	Connecting string `json:"connecting,omitempty"`
}

// LeaveQueue takes the caller out of the queue they are waiting in; a QueueLeft event follows.
type LeaveQueue struct {
	Name string
}

// ActionName returns the action's name.
func (a *LeaveQueue) ActionName() string { return a.Name }

func (a *LeaveQueue) missing() string { return "" }

// MarshalJSON writes the action as BotRunner expects it.
func (a *LeaveQueue) MarshalJSON() ([]byte, error) {
	return json.Marshal(struct {
		Type string `json:"type"`
		Name string `json:"name,omitempty"`
	}{Type: "LeaveQueue", Name: a.Name})
}

// RequestCallback asks the queue to call the person back instead of holding. Only valid after
// the queue offered it. A QueueCallbackScheduled or QueueCallbackRefused event follows.
type RequestCallback struct {
	Name string
	// Number is the number to call back; empty uses the number the caller is on.
	Number string
}

// ActionName returns the action's name.
func (a *RequestCallback) ActionName() string { return a.Name }

func (a *RequestCallback) missing() string { return "" }

// MarshalJSON writes the action as BotRunner expects it.
func (a *RequestCallback) MarshalJSON() ([]byte, error) {
	return json.Marshal(struct {
		Type   string `json:"type"`
		Number string `json:"number,omitempty"`
		Name   string `json:"name,omitempty"`
	}{Type: "RequestCallback", Number: a.Number, Name: a.Name})
}
