package botrunner

import (
	"encoding/json"
	"time"
)

// Action is one thing for BotRunner to do. Actions run in the order you add them. Every action
// has a name; it comes back as [Conversation.LastAction] so you know where the conversation is.
//
// The action types are plain structs you can fill in directly and pass to [Conversation.Add].
// Their zero values are the defaults: a flag that is normally on is expressed as its opposite
// (such as DoNotRecord), a number or duration with a default other than zero uses that default
// when left at zero, and where zero is itself a meaningful setting the field is a pointer whose
// nil means the default (set it with [Ptr]). An action aimed at one connection has a
// ConnectionID; leave it empty for the primary connection.
type Action interface {
	// ActionName returns the name the action was given.
	ActionName() string

	// missing names the required part that has not been filled in, or returns "".
	missing() string
}

// Ptr returns a pointer to value, for the optional fields that are pointers.
func Ptr[T any](value T) *T { return &value }

// Talk says something to the person: spoken on a call, sent as a message elsewhere.
type Talk struct {
	Name         string
	ConnectionID string
	// Message is the text shown in chat and recorded in the transcript.
	Message string
	// SpokenMessage is optional phone-only wording, for pronunciation hints or SSML.
	SpokenMessage string
	UsesSSML      bool
	// LanguageCode defaults to the conversation's language.
	LanguageCode string
	// ChannelType defaults to the channel the conversation is happening on.
	ChannelType ChannelType
	// Voice is a specific speech voice; leave empty for the default.
	Voice string
	// DoNotRecord keeps the message out of the transcript.
	DoNotRecord bool
}

// ActionName returns the action's name.
func (a *Talk) ActionName() string { return a.Name }

func (a *Talk) missing() string {
	if a.Message == "" {
		return "a message"
	}
	return ""
}

// MarshalJSON writes the action as BotRunner expects it.
func (a *Talk) MarshalJSON() ([]byte, error) {
	return json.Marshal(struct {
		Type          string      `json:"type"`
		Message       string      `json:"message"`
		SpokenMessage string      `json:"spokenMessage,omitempty"`
		UsesSSML      bool        `json:"usesSSML"`
		LanguageCode  string      `json:"languageCode,omitempty"`
		ChannelType   ChannelType `json:"channelType"`
		Voice         string      `json:"voice,omitempty"`
		CanRecord     bool        `json:"canRecord"`
		ConnectionID  string      `json:"connectionId"`
		Name          string      `json:"name,omitempty"`
	}{
		Type: "Talk", Message: a.Message, SpokenMessage: a.SpokenMessage, UsesSSML: a.UsesSSML,
		LanguageCode: a.LanguageCode, ChannelType: a.ChannelType, Voice: a.Voice, CanRecord: !a.DoNotRecord,
		ConnectionID: idOrZero(a.ConnectionID), Name: a.Name,
	})
}

// PlayAudio plays audio on a call: raw 16-bit, 8 kHz, mono PCM.
type PlayAudio struct {
	Name         string
	ConnectionID string
	Audio        []byte
	// RepeatCount is how many extra times to play it after the first.
	RepeatCount int
	// ChannelType defaults to the phone.
	ChannelType ChannelType
}

// ActionName returns the action's name.
func (a *PlayAudio) ActionName() string { return a.Name }

func (a *PlayAudio) missing() string {
	if len(a.Audio) == 0 {
		return "audio"
	}
	return ""
}

// MarshalJSON writes the action as BotRunner expects it.
func (a *PlayAudio) MarshalJSON() ([]byte, error) {
	return json.Marshal(struct {
		Type         string      `json:"type"`
		Audio        []byte      `json:"audioAsBase64"`
		Format       string      `json:"format"`
		RepeatCount  int         `json:"repeatCount"`
		ChannelType  ChannelType `json:"channelType"`
		ConnectionID string      `json:"connectionId"`
		Name         string      `json:"name,omitempty"`
	}{
		Type: "PlayAudio", Audio: a.Audio, Format: audioFormat, RepeatCount: a.RepeatCount,
		ChannelType: orDefault(a.ChannelType, ChannelPhone), ConnectionID: idOrZero(a.ConnectionID), Name: a.Name,
	})
}

// SendDTMF presses phone keys on the call, in order: 0-9, *, #, A-D.
type SendDTMF struct {
	Name         string
	ConnectionID string
	Keys         string
}

// ActionName returns the action's name.
func (a *SendDTMF) ActionName() string { return a.Name }

func (a *SendDTMF) missing() string {
	if a.Keys == "" {
		return "keys"
	}
	return ""
}

// MarshalJSON writes the action as BotRunner expects it.
func (a *SendDTMF) MarshalJSON() ([]byte, error) {
	return json.Marshal(struct {
		Type         string `json:"type"`
		Keys         string `json:"keys"`
		ConnectionID string `json:"connectionId"`
		Name         string `json:"name,omitempty"`
	}{Type: "SendDTMF", Keys: a.Keys, ConnectionID: idOrZero(a.ConnectionID), Name: a.Name})
}

// SendSMS sends a one-off text message that expects no reply.
type SendSMS struct {
	Name string
	// ToNumber may be left empty to text the person the bot is talking to.
	ToNumber string
	Message  string
}

// ActionName returns the action's name.
func (a *SendSMS) ActionName() string { return a.Name }

func (a *SendSMS) missing() string { return "" }

// MarshalJSON writes the action as BotRunner expects it.
func (a *SendSMS) MarshalJSON() ([]byte, error) {
	return json.Marshal(struct {
		Type     string `json:"type"`
		ToNumber string `json:"toNumber,omitempty"`
		Message  string `json:"message,omitempty"`
		Name     string `json:"name,omitempty"`
	}{Type: "SendSMS", ToNumber: a.ToNumber, Message: a.Message, Name: a.Name})
}

// ClearAudio stops everything playing or pending on the connection, including an open question.
type ClearAudio struct {
	Name         string
	ConnectionID string
}

// ActionName returns the action's name.
func (a *ClearAudio) ActionName() string { return a.Name }

func (a *ClearAudio) missing() string { return "" }

// MarshalJSON writes the action as BotRunner expects it.
func (a *ClearAudio) MarshalJSON() ([]byte, error) {
	return marshalConnectionAction("ClearAudio", a.ConnectionID, a.Name)
}

// CloseChannel closes one channel of a connection and leaves the others open.
type CloseChannel struct {
	Name         string
	ConnectionID string
	Channel      ChannelType
}

// ActionName returns the action's name.
func (a *CloseChannel) ActionName() string { return a.Name }

func (a *CloseChannel) missing() string { return "" }

// MarshalJSON writes the action as BotRunner expects it.
func (a *CloseChannel) MarshalJSON() ([]byte, error) {
	return json.Marshal(struct {
		Type         string      `json:"type"`
		Channel      ChannelType `json:"channel"`
		ConnectionID string      `json:"connectionId"`
		Name         string      `json:"name,omitempty"`
	}{Type: "CloseChannel", Channel: a.Channel, ConnectionID: idOrZero(a.ConnectionID), Name: a.Name})
}

// EndConversation ends the conversation. Nothing added after it will run.
type EndConversation struct {
	Name         string
	ConnectionID string
}

// ActionName returns the action's name.
func (a *EndConversation) ActionName() string { return a.Name }

func (a *EndConversation) missing() string { return "" }

// MarshalJSON writes the action as BotRunner expects it.
func (a *EndConversation) MarshalJSON() ([]byte, error) {
	return marshalConnectionAction("EndConversation", a.ConnectionID, a.Name)
}

// RecordMessage takes a voicemail: beeps, then records until the caller hangs up, goes quiet,
// presses a key or runs out of time. Say your own "leave a message" prompt first.
type RecordMessage struct {
	Name         string
	ConnectionID string
	// SkillID is the skill whose team receives the message; empty leaves it for the whole
	// account.
	SkillID string
	// MaxDuration is the longest recording, in whole seconds; zero means 120 seconds.
	MaxDuration time.Duration
	// LanguageCode is the language the caller is expected to speak.
	LanguageCode string
}

// ActionName returns the action's name.
func (a *RecordMessage) ActionName() string { return a.Name }

func (a *RecordMessage) missing() string { return "" }

// MarshalJSON writes the action as BotRunner expects it.
func (a *RecordMessage) MarshalJSON() ([]byte, error) {
	return json.Marshal(struct {
		Type         string `json:"type"`
		SkillID      string `json:"skillId,omitempty"`
		MaxSeconds   int    `json:"maxSeconds"`
		LanguageCode string `json:"languageCode,omitempty"`
		ConnectionID string `json:"connectionId"`
		Name         string `json:"name,omitempty"`
	}{
		Type: "RecordMessage", SkillID: a.SkillID, MaxSeconds: seconds(a.MaxDuration, 120),
		LanguageCode: a.LanguageCode, ConnectionID: idOrZero(a.ConnectionID), Name: a.Name,
	})
}

func marshalConnectionAction(typeName, connectionID, name string) ([]byte, error) {
	return json.Marshal(struct {
		Type         string `json:"type"`
		ConnectionID string `json:"connectionId"`
		Name         string `json:"name,omitempty"`
	}{Type: typeName, ConnectionID: idOrZero(connectionID), Name: name})
}

// seconds converts a duration to whole seconds, using fallback when it is zero.
func seconds(d time.Duration, fallback int) int {
	if d == 0 {
		return fallback
	}
	return int(d / time.Second)
}
