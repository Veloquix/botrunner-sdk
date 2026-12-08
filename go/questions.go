package botrunner

import (
	"encoding/json"
	"time"
)

// Question holds what every question has in common and is embedded in [AskQuestion] and
// [AskAudio]. A question asks the person something and waits for an answer. Chain the Accept…
// and Show… methods to say what a valid answer looks like; the answer arrives as the next
// event. Only one question can be open at a time, so make it the last action of the turn.
//
// The question and its answer are kept in the transcript, and the person can start answering
// before the question has finished playing, unless the corresponding field says otherwise.
type Question struct {
	Name         string
	ConnectionID string
	// LanguageCode defaults to the conversation's language.
	LanguageCode string
	// ChannelType defaults to the channel the conversation is happening on.
	ChannelType   ChannelType
	VoiceTimeouts *VoiceTimeouts
	SMSTimeouts   *TextTimeouts
	ChatTimeouts  *TextTimeouts
	// DoNotRecordQuestion keeps the question out of the transcript.
	DoNotRecordQuestion bool
	// DoNotRecordAnswer keeps the answer out of the transcript.
	DoNotRecordAnswer bool
	// ProcessOnHangup treats what was heard so far as the answer if the caller hangs up
	// mid-answer.
	ProcessOnHangup bool
	// NoInterruption makes the person wait until the question has finished playing before they
	// can answer.
	NoInterruption bool
	// AllowOmnichannel lets the person answer on a different channel than the one the question
	// was asked on.
	AllowOmnichannel bool
	AllowedInputs    []AllowedInput
}

// AcceptNumber accepts a number, spoken or keyed. Lengths count digits.
func (q *Question) AcceptNumber(input NumericInput) *Question { return q.With(&input) }

// AcceptText accepts free text, optionally limited by length or a regular expression.
func (q *Question) AcceptText(input StringInput) *Question { return q.With(&input) }

// AcceptYesNo accepts a yes or a no.
func (q *Question) AcceptYesNo() *Question { return q.With(&YesNoInput{}) }

// AcceptMenu accepts one option from a menu; each option is a phone key plus the words that
// also select it.
func (q *Question) AcceptMenu(options ...MenuOption) *Question {
	return q.With(&DTMFInput{Options: options})
}

// AcceptNaturalLanguage has the answer interpreted for you: give instructions to follow,
// intents to choose between, entities to extract, or any mix. It arrives as an
// NLPAnswerReceived event.
func (q *Question) AcceptNaturalLanguage(input NLPInput) *Question { return q.With(&input) }

// AllowHelp lets the person ask for help; it arrives as a UserWantsHelp event.
func (q *Question) AllowHelp() *Question {
	q.other().AllowHelp = true
	return q
}

// AllowDontKnow lets the person say they do not know; it arrives as a UserDoesntKnow event.
func (q *Question) AllowDontKnow() *Question {
	q.other().AllowDontKnow = true
	return q
}

// AllowWait lets the person ask for a moment. BotRunner says onWaitMessage, waits up to
// maxWait (in whole minutes; zero means 3 minutes), then says onWaitEndedMessage.
func (q *Question) AllowWait(onWaitMessage, onWaitEndedMessage string, maxWait time.Duration) *Question {
	other := q.other()
	other.AllowWait = true
	other.OnWaitMessage = onWaitMessage
	other.OnWaitEndedMessage = onWaitEndedMessage
	other.MaxWait = orDefault(maxWait, 3*time.Minute)
	return q
}

// ShowYesNoButtons shows yes and no buttons on web chat. Add a [WebchatYesNoInput] with
// [Question.With] to choose the labels.
func (q *Question) ShowYesNoButtons() *Question { return q.With(&WebchatYesNoInput{}) }

// ShowChoices shows a list of choices on web chat; the answer's value is the chosen option's
// value.
func (q *Question) ShowChoices(choices ...Choice) *Question {
	return q.With(&WebchatSelectionInput{Options: choices})
}

// ShowDatePicker shows a date picker on web chat.
func (q *Question) ShowDatePicker(input WebchatDateInput) *Question { return q.With(&input) }

// ShowTimePicker shows a time picker on web chat.
func (q *Question) ShowTimePicker(input WebchatTimeInput) *Question { return q.With(&input) }

// ShowEmailField shows an email field on web chat.
func (q *Question) ShowEmailField() *Question { return q.With(&WebchatEmailInput{}) }

// ShowPhoneNumberField shows a phone number field on web chat.
func (q *Question) ShowPhoneNumberField() *Question { return q.With(&WebchatPhoneNumberInput{}) }

// ShowCallIn asks the person, on web chat, to phone in and keeps the chat open while they do.
// Pair it with [Conversation.ExpectContacts] so their call joins this conversation.
func (q *Question) ShowCallIn(input WebchatCallInInput) *Question { return q.With(&input) }

// With adds an input you built yourself.
func (q *Question) With(input AllowedInput) *Question {
	q.AllowedInputs = append(q.AllowedInputs, input)
	return q
}

// WithVoiceTimeouts sets, for the phone, how long to wait in silence before giving up on an
// answer, and how long a pause ends one.
func (q *Question) WithVoiceTimeouts(timeouts VoiceTimeouts) *Question {
	q.VoiceTimeouts = &timeouts
	return q
}

// WithChatTimeouts sets, for web chat, how long to wait for an answer (zero waits forever) and
// how long to keep collecting follow-up messages as one answer.
func (q *Question) WithChatTimeouts(timeouts TextTimeouts) *Question {
	q.ChatTimeouts = &timeouts
	return q
}

// WithSMSTimeouts sets the same for text messages as [Question.WithChatTimeouts] does for web
// chat.
func (q *Question) WithSMSTimeouts(timeouts TextTimeouts) *Question {
	q.SMSTimeouts = &timeouts
	return q
}

func (q *Question) other() *OtherInputs {
	for _, input := range q.AllowedInputs {
		if other, ok := input.(*OtherInputs); ok {
			return other
		}
	}
	other := &OtherInputs{}
	q.AllowedInputs = append(q.AllowedInputs, other)
	return other
}

// questionWire is the part of the wire format every question shares.
type questionWire struct {
	LanguageCode      string         `json:"languageCode,omitempty"`
	ChannelType       ChannelType    `json:"channelType"`
	VoiceTimeouts     *VoiceTimeouts `json:"voiceChannelOverrides,omitempty"`
	SMSTimeouts       *TextTimeouts  `json:"smsChannelOverrides,omitempty"`
	ChatTimeouts      *TextTimeouts  `json:"chatChannelOverrides,omitempty"`
	CanRecord         bool           `json:"canRecord"`
	CanRecordResponse bool           `json:"canRecordResponse"`
	ProcessOnHangup   bool           `json:"processOnHangup"`
	AllowInterruption bool           `json:"allowInterruption"`
	AllowOmnichannel  bool           `json:"allowOmnichannel"`
	AllowedInputs     []AllowedInput `json:"allowedInputs"`
	ConnectionID      string         `json:"connectionId"`
	Name              string         `json:"name,omitempty"`
}

func (q *Question) wire() questionWire {
	return questionWire{
		LanguageCode: q.LanguageCode, ChannelType: q.ChannelType, VoiceTimeouts: q.VoiceTimeouts,
		SMSTimeouts: q.SMSTimeouts, ChatTimeouts: q.ChatTimeouts, CanRecord: !q.DoNotRecordQuestion,
		CanRecordResponse: !q.DoNotRecordAnswer, ProcessOnHangup: q.ProcessOnHangup,
		AllowInterruption: !q.NoInterruption, AllowOmnichannel: q.AllowOmnichannel,
		AllowedInputs: list(q.AllowedInputs), ConnectionID: idOrZero(q.ConnectionID), Name: q.Name,
	}
}

// AskQuestion is a question asked in words.
type AskQuestion struct {
	Question
	// Message is the text shown in chat and recorded in the transcript.
	Message string
	// SpokenMessage is optional phone-only wording, for pronunciation hints or SSML.
	SpokenMessage string
	UsesSSML      bool
	// Voice is a specific speech voice; leave empty for the default.
	Voice string
	// Sensitive is set when the answer is expected to contain sensitive information.
	Sensitive bool
}

// ActionName returns the action's name.
func (a *AskQuestion) ActionName() string { return a.Name }

func (a *AskQuestion) missing() string {
	if a.Message == "" {
		return "a message"
	}
	return ""
}

// MarshalJSON writes the action as BotRunner expects it.
func (a *AskQuestion) MarshalJSON() ([]byte, error) {
	return json.Marshal(struct {
		Type          string `json:"type"`
		Message       string `json:"message"`
		SpokenMessage string `json:"spokenMessage,omitempty"`
		UsesSSML      bool   `json:"usesSSML"`
		Voice         string `json:"voice,omitempty"`
		Sensitive     bool   `json:"sensitive"`
		questionWire
	}{
		Type: "AskQuestion", Message: a.Message, SpokenMessage: a.SpokenMessage, UsesSSML: a.UsesSSML,
		Voice: a.Voice, Sensitive: a.Sensitive, questionWire: a.wire(),
	})
}

// AskAudio is a question asked by playing audio you supply: raw 16-bit, 8 kHz, mono PCM.
type AskAudio struct {
	Question
	Audio []byte
	// RepeatCount is how many extra times to play the audio after the first.
	RepeatCount int
}

// ActionName returns the action's name.
func (a *AskAudio) ActionName() string { return a.Name }

func (a *AskAudio) missing() string {
	if len(a.Audio) == 0 {
		return "audio"
	}
	return ""
}

// MarshalJSON writes the action as BotRunner expects it.
func (a *AskAudio) MarshalJSON() ([]byte, error) {
	type output struct {
		Type        string `json:"type"`
		Audio       []byte `json:"base64"`
		Format      string `json:"format"`
		RepeatCount int    `json:"repeatCount"`
	}
	return json.Marshal(struct {
		Type   string `json:"type"`
		Output output `json:"output"`
		questionWire
	}{
		Type:         "Ask",
		Output:       output{Type: "AudioOutput", Audio: a.Audio, Format: audioFormat, RepeatCount: a.RepeatCount},
		questionWire: a.wire(),
	})
}

// VoiceTimeouts are a question's waiting times on the phone. A zero field keeps the default.
type VoiceTimeouts struct {
	// Silence is how long to wait in silence before giving up on an answer.
	Silence time.Duration
	// Pause is how long a pause ends an answer.
	Pause time.Duration
}

// MarshalJSON writes the timeouts as BotRunner expects them.
func (t *VoiceTimeouts) MarshalJSON() ([]byte, error) {
	return json.Marshal(struct {
		Silence *int `json:"silenceTimeoutInMilliseconds,omitempty"`
		Pause   *int `json:"segmentationSilenceTimeoutInMilliseconds,omitempty"`
	}{Silence: positive(t.Silence, time.Millisecond), Pause: positive(t.Pause, time.Millisecond)})
}

// TextTimeouts are a question's waiting times on web chat or text messages, in whole seconds.
// A nil field keeps the default; zero is a setting of its own, so set the fields with [Ptr].
type TextTimeouts struct {
	// Silence is how long to wait for an answer; zero waits forever.
	Silence *time.Duration
	// Pause is how long to keep collecting follow-up messages as one answer.
	Pause *time.Duration
}

// MarshalJSON writes the timeouts as BotRunner expects them.
func (t *TextTimeouts) MarshalJSON() ([]byte, error) {
	return json.Marshal(struct {
		Silence *int `json:"silenceTimeoutInSeconds,omitempty"`
		Pause   *int `json:"segmentationSilenceInSeconds,omitempty"`
	}{Silence: optionalSeconds(t.Silence), Pause: optionalSeconds(t.Pause)})
}

func positive(d time.Duration, unit time.Duration) *int {
	if d == 0 {
		return nil
	}
	return Ptr(int(d / unit))
}

func optionalSeconds(d *time.Duration) *int {
	if d == nil {
		return nil
	}
	return Ptr(int(*d / time.Second))
}

func positiveInt(n int) *int {
	if n == 0 {
		return nil
	}
	return &n
}

// AllowedInput is one kind of answer a question accepts: *NumericInput, *StringInput,
// *YesNoInput, *DTMFInput, *OtherInputs, *NLPInput or one of the Webchat… inputs.
type AllowedInput interface {
	isAllowedInput()
}

// NumericInput accepts a number, spoken or keyed.
type NumericInput struct {
	// MinLength and MaxLength count digits; zero means no limit.
	MinLength    int
	MaxLength    int
	AllowDecimal bool
	// Pattern is a regular expression the answer must match.
	Pattern string
	// FinishKey is the phone key that ends keyed entry, e.g. "#".
	FinishKey string
	Mode      InputMode
}

func (*NumericInput) isAllowedInput() {}

// MarshalJSON writes the input as BotRunner expects it.
func (i *NumericInput) MarshalJSON() ([]byte, error) {
	return json.Marshal(struct {
		Type         string    `json:"type"`
		MinLength    *int      `json:"minLength,omitempty"`
		MaxLength    *int      `json:"maxLength,omitempty"`
		AllowDecimal bool      `json:"allowDecimal"`
		Pattern      string    `json:"regexValidation,omitempty"`
		FinishKey    string    `json:"finishDTMFKey,omitempty"`
		Mode         InputMode `json:"voiceAndDTMFUsage"`
	}{
		Type: "NumericInput", MinLength: positiveInt(i.MinLength), MaxLength: positiveInt(i.MaxLength),
		AllowDecimal: i.AllowDecimal, Pattern: i.Pattern, FinishKey: i.FinishKey, Mode: i.Mode,
	})
}

// StringInput accepts free text.
type StringInput struct {
	// MinLength and MaxLength count characters; zero means no limit.
	MinLength int
	MaxLength int
	// Pattern is a regular expression the answer must match.
	Pattern string
	// FinishKey is the phone key that ends keyed entry, e.g. "#".
	FinishKey string
	Mode      InputMode
}

func (*StringInput) isAllowedInput() {}

// MarshalJSON writes the input as BotRunner expects it.
func (i *StringInput) MarshalJSON() ([]byte, error) {
	return json.Marshal(struct {
		Type      string    `json:"type"`
		MinLength *int      `json:"minLength,omitempty"`
		MaxLength *int      `json:"maxLength,omitempty"`
		Pattern   string    `json:"regexValidation,omitempty"`
		FinishKey string    `json:"finishDTMFKey,omitempty"`
		Mode      InputMode `json:"voiceAndDTMFUsage"`
	}{
		Type: "StringInput", MinLength: positiveInt(i.MinLength), MaxLength: positiveInt(i.MaxLength),
		Pattern: i.Pattern, FinishKey: i.FinishKey, Mode: i.Mode,
	})
}

// YesNoInput accepts a yes or a no.
type YesNoInput struct {
	Mode InputMode
}

func (*YesNoInput) isAllowedInput() {}

// MarshalJSON writes the input as BotRunner expects it.
func (i *YesNoInput) MarshalJSON() ([]byte, error) {
	return json.Marshal(struct {
		Type string    `json:"type"`
		Mode InputMode `json:"voiceAndDTMFUsage"`
	}{Type: "YesNoInput", Mode: i.Mode})
}

// DTMFInput accepts one option from a menu.
type DTMFInput struct {
	Options []MenuOption
	Mode    InputMode
}

func (*DTMFInput) isAllowedInput() {}

// MarshalJSON writes the input as BotRunner expects it.
func (i *DTMFInput) MarshalJSON() ([]byte, error) {
	return json.Marshal(struct {
		Type    string       `json:"type"`
		Options []MenuOption `json:"allowedEntries"`
		Mode    InputMode    `json:"voiceAndDTMFUsage"`
	}{Type: "DTMFInput", Options: list(i.Options), Mode: i.Mode})
}

// MenuOption is a menu option: the phone key that selects it and the spoken words that also do.
type MenuOption struct {
	Key      string
	Keywords []string
}

// NewMenuOption returns a menu option for a phone key and the spoken words that also select it.
func NewMenuOption(key string, keywords ...string) MenuOption {
	return MenuOption{Key: key, Keywords: keywords}
}

// MarshalJSON writes the option as BotRunner expects it.
func (o MenuOption) MarshalJSON() ([]byte, error) {
	return json.Marshal(struct {
		Key      string   `json:"key,omitempty"`
		Keywords []string `json:"keywords"`
	}{Key: o.Key, Keywords: list(o.Keywords)})
}

// OtherInputs are the things a person may say instead of answering. The AllowHelp,
// AllowDontKnow and AllowWait methods of [Question] fill it in for you.
type OtherInputs struct {
	AllowDontKnow bool
	AllowHelp     bool
	AllowWait     bool
	// MaxWait is how long the person may take after asking for a moment, in whole minutes.
	MaxWait            time.Duration
	OnWaitMessage      string
	OnWaitEndedMessage string
}

func (*OtherInputs) isAllowedInput() {}

// MarshalJSON writes the input as BotRunner expects it.
func (i *OtherInputs) MarshalJSON() ([]byte, error) {
	return json.Marshal(struct {
		Type               string `json:"type"`
		AllowDontKnow      bool   `json:"allowIDontKnow"`
		AllowHelp          bool   `json:"allowHelp"`
		AllowWait          bool   `json:"allowWait"`
		MaxWaitInMinutes   int    `json:"maxWaitInMinutes"`
		OnWaitMessage      string `json:"onWaitMessage,omitempty"`
		OnWaitEndedMessage string `json:"onWaitEndedMessage,omitempty"`
	}{
		Type: "OtherInputs", AllowDontKnow: i.AllowDontKnow, AllowHelp: i.AllowHelp, AllowWait: i.AllowWait,
		MaxWaitInMinutes: int(i.MaxWait / time.Minute), OnWaitMessage: i.OnWaitMessage,
		OnWaitEndedMessage: i.OnWaitEndedMessage,
	})
}

// NLPInput has the answer interpreted by natural-language understanding.
type NLPInput struct {
	Instructions string
	Intents      []NLPIntent
	Entities     []NLPEntity
}

func (*NLPInput) isAllowedInput() {}

// MarshalJSON writes the input as BotRunner expects it.
func (i *NLPInput) MarshalJSON() ([]byte, error) {
	return json.Marshal(struct {
		Type         string      `json:"type"`
		Instructions string      `json:"instructions,omitempty"`
		Intents      []NLPIntent `json:"intents"`
		Entities     []NLPEntity `json:"entities"`
	}{Type: "NLPInput", Instructions: i.Instructions, Intents: list(i.Intents), Entities: list(i.Entities)})
}

// WebchatYesNoInput shows yes and no buttons on web chat. Empty labels mean "Yes" and "No".
type WebchatYesNoInput struct {
	YesLabel string
	NoLabel  string
}

func (*WebchatYesNoInput) isAllowedInput() {}

// MarshalJSON writes the input as BotRunner expects it.
func (i *WebchatYesNoInput) MarshalJSON() ([]byte, error) {
	return json.Marshal(struct {
		Type     string `json:"type"`
		YesLabel string `json:"yesLabel"`
		NoLabel  string `json:"noLabel"`
	}{Type: "WebchatYesNoInput", YesLabel: orDefault(i.YesLabel, "Yes"), NoLabel: orDefault(i.NoLabel, "No")})
}

// WebchatSelectionInput shows a list of choices on web chat.
type WebchatSelectionInput struct {
	Options []Choice
}

func (*WebchatSelectionInput) isAllowedInput() {}

// MarshalJSON writes the input as BotRunner expects it.
func (i *WebchatSelectionInput) MarshalJSON() ([]byte, error) {
	return json.Marshal(struct {
		Type    string   `json:"type"`
		Options []Choice `json:"options"`
	}{Type: "WebchatSelectionInput", Options: list(i.Options)})
}

// Choice is one choice in a web chat list: the value you get back and what the person sees.
// An empty label shows the value.
type Choice struct {
	Value string
	Label string
}

// MarshalJSON writes the choice as BotRunner expects it.
func (c Choice) MarshalJSON() ([]byte, error) {
	return json.Marshal(struct {
		Value string `json:"value,omitempty"`
		Label string `json:"label,omitempty"`
	}{Value: c.Value, Label: orDefault(c.Label, c.Value)})
}

// WebchatDateInput shows a date picker on web chat. A zero date sets no limit.
type WebchatDateInput struct {
	Minimum Date
	Maximum Date
}

func (*WebchatDateInput) isAllowedInput() {}

// MarshalJSON writes the input as BotRunner expects it.
func (i *WebchatDateInput) MarshalJSON() ([]byte, error) {
	return json.Marshal(struct {
		Type    string `json:"type"`
		Minimum string `json:"minimum,omitempty"`
		Maximum string `json:"maximum,omitempty"`
	}{Type: "WebchatDateInput", Minimum: optionalText(i.Minimum), Maximum: optionalText(i.Maximum)})
}

// WebchatTimeInput shows a time picker on web chat. A zero time sets no limit.
type WebchatTimeInput struct {
	Minimum TimeOfDay
	Maximum TimeOfDay
	// Step is the spacing of the times offered, in whole seconds; zero means one minute.
	Step time.Duration
}

func (*WebchatTimeInput) isAllowedInput() {}

// MarshalJSON writes the input as BotRunner expects it.
func (i *WebchatTimeInput) MarshalJSON() ([]byte, error) {
	return json.Marshal(struct {
		Type        string `json:"type"`
		Minimum     string `json:"minimum,omitempty"`
		Maximum     string `json:"maximum,omitempty"`
		StepSeconds int    `json:"stepSeconds"`
	}{
		Type: "WebchatTimeInput", Minimum: optionalText(i.Minimum), Maximum: optionalText(i.Maximum),
		StepSeconds: seconds(i.Step, 60),
	})
}

// WebchatEmailInput shows an email field on web chat.
type WebchatEmailInput struct{}

func (*WebchatEmailInput) isAllowedInput() {}

// MarshalJSON writes the input as BotRunner expects it.
func (i *WebchatEmailInput) MarshalJSON() ([]byte, error) {
	return []byte(`{"type":"WebchatEmailInput"}`), nil
}

// WebchatPhoneNumberInput shows a phone number field on web chat.
type WebchatPhoneNumberInput struct{}

func (*WebchatPhoneNumberInput) isAllowedInput() {}

// MarshalJSON writes the input as BotRunner expects it.
func (i *WebchatPhoneNumberInput) MarshalJSON() ([]byte, error) {
	return []byte(`{"type":"WebchatPhoneNumberInput"}`), nil
}

// WebchatCallInInput asks the person, on web chat, to phone in.
type WebchatCallInInput struct {
	// NumberToCall is the number to call; empty uses the bot's own voice line.
	NumberToCall string
	// Instructions are shown beside the number.
	Instructions string
}

func (*WebchatCallInInput) isAllowedInput() {}

// MarshalJSON writes the input as BotRunner expects it.
func (i *WebchatCallInInput) MarshalJSON() ([]byte, error) {
	return json.Marshal(struct {
		Type         string `json:"type"`
		NumberToCall string `json:"numberToCall,omitempty"`
		Instructions string `json:"instructions,omitempty"`
	}{Type: "WebchatCallInInput", NumberToCall: i.NumberToCall, Instructions: i.Instructions})
}

// optionalText returns the text of a date or time, or "" when it is the zero value.
func optionalText[T interface {
	comparable
	String() string
}](value T) string {
	var zero T
	if value == zero {
		return ""
	}
	return value.String()
}
