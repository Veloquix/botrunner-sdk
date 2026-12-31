package botrunner

import (
	"bytes"
	"encoding/json"
	"net/http"
	"reflect"
	"slices"
	"strings"
)

// Conversation is one turn of a conversation. BotRunner calls your bot whenever something
// happens; this tells you what happened (Event), what the conversation knows (Variables, Tags,
// Transcript), and collects what you want done next (Say, Ask, Add and friends). Whatever you
// queue is sent when your handler returns.
//
// The queueing methods do not return errors. A mistake, such as asking on a channel that is not
// open, is remembered instead: [Conversation.Err] reports it, and the turn then fails rather
// than sending a partial reply.
type Conversation struct {
	ID            string
	AccountID     string
	ApplicationID string

	// IsActive is false once every channel has closed; nothing more can be said or asked.
	IsActive bool

	// Event is what just happened. It is never nil; an event this SDK does not know is an
	// *UnknownEvent.
	Event Event

	// LastAction is the name of the action the event relates to, or empty at the start of a
	// conversation.
	LastAction string

	// Channel is the channel the event happened on, and the default for what you say next. It
	// is ChannelUnknown when the conversation spans several channels and the event is not tied
	// to one; name the channel yourself then.
	Channel ChannelType

	// Primary is the person who reached the bot (or whom the bot reached).
	Primary *Connection

	// Secondary is a second party the bot dialed, typically an agent; nil until there is one.
	Secondary *Connection

	Variables *Variables
	Tags      *Tags

	// Sender says who is writing, for web chat, email and text conversations.
	Sender Sender

	// Transcript is everything said so far, oldest first.
	Transcript []TranscriptLine

	// CustomerHistory is what is known about the person from earlier conversations; nil when
	// nothing was looked up.
	CustomerHistory *CustomerHistory

	// SecretNames are the names of the application's secrets; fetch values with
	// [Conversation.Secret].
	SecretNames []string

	// Files are the paths of the files attached to the application; fetch one with
	// [Conversation.File].
	Files []string

	messages     *MessageCatalog
	client       *http.Client
	botRunnerURL string
	secretKey    string
	actions      []Action
	err          error
}

// ParseOptions are the optional settings of [ParseConversation].
type ParseOptions struct {
	AccountID     string
	ApplicationID string
	// Messages is the catalog [Conversation.Text] reads from.
	Messages *MessageCatalog
	// HTTPClient is used to fetch secrets and files; nil means [http.DefaultClient].
	HTTPClient *http.Client
}

// ParseConversation builds a conversation from the JSON body of a webhook call, without
// checking where it came from. It is meant for unit-testing your bot; options may be nil.
func ParseConversation(body []byte, options *ParseOptions) (*Conversation, error) {
	if options == nil {
		options = &ParseOptions{}
	}

	if bytes.Equal(bytes.TrimSpace(body), []byte("null")) {
		return nil, errorf("The webhook request was empty.")
	}
	var request wireRequest
	if err := json.Unmarshal(body, &request); err != nil {
		return nil, &Error{Message: "The webhook request could not be read.", Err: err}
	}
	event, err := decodeEvent(request.State)
	if err != nil {
		return nil, &Error{Message: "The webhook request could not be read.", Err: err}
	}

	c := &Conversation{
		ID:              request.ConversationID,
		AccountID:       options.AccountID,
		ApplicationID:   options.ApplicationID,
		IsActive:        request.IsActive,
		Event:           event,
		LastAction:      request.LastAction,
		Variables:       newVariables(request.Variables),
		Tags:            newTags(request.Tags),
		Transcript:      request.Transcript,
		CustomerHistory: request.CustomerHistory,
		SecretNames:     request.SecretNames,
		Files:           request.Files,
		messages:        options.Messages,
		client:          options.HTTPClient,
		botRunnerURL:    request.BotRunnerURL,
		secretKey:       request.SecretKey,
	}
	c.Sender = Sender{variables: c.Variables}

	c.Primary = &Connection{ID: request.ConnectionID}
	if primary := request.PrimaryConnection; primary != nil {
		c.Primary.ID = primary.ID
		if primary.Channels != nil {
			c.Primary.Channels = *primary.Channels
		} else if request.CurrentChannels != nil {
			c.Primary.Channels = *request.CurrentChannels
		}
	} else if request.CurrentChannels != nil {
		c.Primary.Channels = *request.CurrentChannels
	}
	if secondary := request.SecondaryConnection; secondary != nil {
		c.Secondary = &Connection{ID: secondary.ID}
		if secondary.Channels != nil {
			c.Secondary.Channels = *secondary.Channels
		}
	}

	c.Channel = c.resolveChannel()
	return c, nil
}

// UserNumber returns the person's phone number, from the call or text channel.
func (c *Conversation) UserNumber() string {
	switch channels := c.Primary.Channels; {
	case channels.Phone != nil && channels.Phone.UserNumber != "":
		return channels.Phone.UserNumber
	case channels.SMS != nil:
		return channels.SMS.UserNumber
	}
	return ""
}

// BotNumber returns the bot's phone number the person called or texted.
func (c *Conversation) BotNumber() string {
	switch channels := c.Primary.Channels; {
	case channels.Phone != nil && channels.Phone.BotNumber != "":
		return channels.Phone.BotNumber
	case channels.SMS != nil:
		return channels.SMS.BotNumber
	}
	return ""
}

// Actions returns the actions queued so far this turn, in order.
func (c *Conversation) Actions() []Action { return slices.Clone(c.actions) }

// Err returns the first mistake made while queueing actions or reading messages this turn, or
// nil. The same error is returned when the response is built.
func (c *Conversation) Err() error { return c.err }

// Language returns the language the bot speaks and listens in, as a code such as
// [LangEnglishUnitedStates]. It starts as US English and stays set for the rest of the
// conversation.
func (c *Conversation) Language() string {
	if language, ok := c.Variables.Get(varCurrentLanguage); ok {
		return language
	}
	return defaultLanguage
}

// SetLanguage changes the language the bot speaks and listens in. It needs a language code such
// as "en-US" and returns an error for a blank one.
func (c *Conversation) SetLanguage(languageCode string) error {
	languageCode = strings.TrimSpace(languageCode)
	if languageCode == "" {
		return errorf("Language needs a language code such as en-US.")
	}
	c.Variables.Set(varCurrentLanguage, languageCode)
	return nil
}

// Failures returns a counter for your own retry logic, kept across turns. It starts at zero.
func (c *Conversation) Failures() int {
	count, _ := c.Variables.Int(varFailureCount)
	return count
}

// SetFailures sets the counter returned by [Conversation.Failures].
func (c *Conversation) SetFailures(count int) { c.Variables.SetInt(varFailureCount, count) }

// TimeZone returns the IANA time zone the bot works in, e.g. "America/Chicago". LLM chats are
// told the current date and time in it. It is empty when unset, which means US Central.
func (c *Conversation) TimeZone() string {
	return strings.TrimSpace(c.Variables.Value(varTimeZone))
}

// SetTimeZone sets the IANA time zone the bot works in; a blank value unsets it.
func (c *Conversation) SetTimeZone(timeZone string) {
	c.setOrRemove(varTimeZone, strings.TrimSpace(timeZone))
}

// SaveCustomerHistory reports whether this conversation is remembered for the next time the
// person gets in touch.
func (c *Conversation) SaveCustomerHistory() bool { return c.flag(varSaveCustomerHistory) }

// SetSaveCustomerHistory chooses whether this conversation is remembered for the next time the
// person gets in touch.
func (c *Conversation) SetSaveCustomerHistory(save bool) {
	c.Variables.SetBool(varSaveCustomerHistory, save)
}

// CustomerHistoryDetails returns your own notes to store with the remembered conversation.
func (c *Conversation) CustomerHistoryDetails() string {
	return c.Variables.Value(varCustomerHistoryDetails)
}

// SetCustomerHistoryDetails sets your own notes to store with the remembered conversation; an
// empty value removes them.
func (c *Conversation) SetCustomerHistoryDetails(details string) {
	c.setOrRemove(varCustomerHistoryDetails, details)
}

// ParkConversation reports whether the conversation stays reachable for a while after it ends,
// so the person can pick it back up by text, chat or email.
func (c *Conversation) ParkConversation() bool { return c.flag(varParkConversation) }

// SetParkConversation chooses whether the conversation stays reachable for a while after it
// ends.
func (c *Conversation) SetParkConversation(park bool) {
	c.Variables.SetBool(varParkConversation, park)
}

// ParkingMinutes returns how many minutes a parked conversation stays reachable; zero means the
// default of 15.
func (c *Conversation) ParkingMinutes() int {
	if minutes, ok := c.Variables.Int(varParkingMinutes); ok && minutes > 0 {
		return minutes
	}
	return 0
}

// SetParkingMinutes sets how many minutes a parked conversation stays reachable; zero or less
// goes back to the default.
func (c *Conversation) SetParkingMinutes(minutes int) {
	if minutes > 0 {
		c.Variables.SetInt(varParkingMinutes, minutes)
	} else {
		c.Variables.Remove(varParkingMinutes)
	}
}

// ExpectContacts tells BotRunner how else this person may get in touch: a phone number, an
// email address, or a code they will type into a web chat ("code:123456"). Anything arriving
// from one of them joins this conversation instead of starting a new one.
func (c *Conversation) ExpectContacts(contacts ...string) {
	var all []string
	add := func(contact string) {
		contact = strings.TrimSpace(contact)
		known := slices.ContainsFunc(all, func(existing string) bool { return strings.EqualFold(existing, contact) })
		if contact != "" && !known {
			all = append(all, contact)
		}
	}
	for _, contact := range strings.Split(c.Variables.Value(varExpectedContacts), ",") {
		add(contact)
	}
	for _, contact := range contacts {
		add(contact)
	}

	if len(all) > 0 {
		c.Variables.Set(varExpectedContacts, strings.Join(all, ","))
	}
}

// Text returns the wording of a message from the catalog in the conversation's language. When
// the catalog has no such message in that language it returns the empty string and the turn
// fails with an error; see [Conversation.Err].
func (c *Conversation) Text(key string) string {
	text, ok := c.messages.Find(key, c.Language())
	if !ok {
		c.fail(errorf("There is no message '%s' for language %s.", key, c.Language()))
	}
	return text
}

// Say says something: spoken on a call, sent as a message elsewhere, in the conversation's
// language and on its channel. Add a [Talk] yourself for phone-only wording, another channel,
// language or voice.
func (c *Conversation) Say(name, message string) *Conversation {
	return c.Add(&Talk{Name: name, Message: message})
}

// Ask asks a question and returns it so you can chain what answers it accepts, e.g.
// c.Ask("age", "How old are you?").AcceptNumber(botrunner.NumericInput{}). The answer arrives
// as the next event. Set further fields on the returned question, or add an [AskQuestion]
// yourself.
func (c *Conversation) Ask(name, message string) *AskQuestion {
	question := &AskQuestion{Question: Question{Name: name}, Message: message}
	c.Add(question)
	return question
}

// AskWithAudio asks a question by playing your own audio (raw 16-bit, 8 kHz, mono PCM) instead
// of speaking text, and returns it so you can chain what answers it accepts.
func (c *Conversation) AskWithAudio(name string, audio []byte) *AskAudio {
	question := &AskAudio{Question: Question{Name: name, ChannelType: ChannelPhone}, Audio: audio}
	c.Add(question)
	return question
}

// PlayAudio plays audio on the call: raw 16-bit, 8 kHz, mono PCM.
func (c *Conversation) PlayAudio(name string, audio []byte) *Conversation {
	return c.Add(&PlayAudio{Name: name, Audio: audio})
}

// SendDTMF presses phone keys on the call, e.g. to get through another system's menu.
func (c *Conversation) SendDTMF(name, keys string) *Conversation {
	return c.Add(&SendDTMF{Name: name, Keys: keys})
}

// SendSMS sends a one-off text message to the person the bot is talking to. Add a [SendSMS]
// yourself to text another number.
func (c *Conversation) SendSMS(name, message string) *Conversation {
	return c.Add(&SendSMS{Name: name, Message: message})
}

// Analyze interprets text you already have by following your instructions, without saying
// anything; the result arrives as an NLPAnalysisComplete event. Add an [NLPAnalysis] yourself
// to give intents or entities.
func (c *Conversation) Analyze(name, text, instructions string) *Conversation {
	return c.Add(&NLPAnalysis{Name: name, Text: text, Instructions: instructions})
}

// AnswerToolCalls answers an LLMToolCalls event with the results of the functions the model
// asked for.
func (c *Conversation) AnswerToolCalls(name, chatName string, results ...ToolResult) *Conversation {
	return c.Add(&LLMToolResults{Name: name, ChatName: chatName, Results: results})
}

// Listen starts listening in the background of a call for any of the keywords; a
// ListenerTriggered event arrives when one is heard. The action name doubles as the listener's
// name.
func (c *Conversation) Listen(name string, keywords ...string) *Conversation {
	return c.Add(&BackgroundListener{Name: name, Triggers: []Trigger{&KeywordTrigger{Name: name, Keywords: keywords}}})
}

// StopListening stops the named background listener, or every listener when listenerName is
// empty.
func (c *Conversation) StopListening(name, listenerName string) *Conversation {
	return c.Add(&StopListener{Name: name, ListenerName: listenerName})
}

// Dial calls a second party while the caller stays with the bot. A ConnectionMade or
// ConnectionMissed event follows; bridge the two with [Conversation.Connect].
func (c *Conversation) Dial(name, to string) *Conversation {
	return c.Add(&DialConnection{Name: name, To: to})
}

// DialSkill rings every available agent holding the named skill and takes the first to answer.
func (c *Conversation) DialSkill(name, skillName string) *Conversation {
	return c.Add(&DialSkill{Name: name, SkillName: skillName})
}

// ConnectCallToSkill puts the caller through to whoever answers the named skill's ring, in one
// request. A single ConnectCallFinished event follows, saying how it went. Add a [ConnectCall]
// yourself to set a polite hangup or another ring time.
func (c *Conversation) ConnectCallToSkill(name, skillName string) *Conversation {
	return c.Add(&ConnectCall{Name: name, SkillName: skillName})
}

// ConnectCall does the same to one destination: [AgentDestination], [LocationDestination], or a
// phone number.
func (c *Conversation) ConnectCall(name, to string) *Conversation {
	return c.Add(&ConnectCall{Name: name, To: to})
}

// Connect bridges the caller and the party the bot dialed so they can talk.
func (c *Conversation) Connect(name string) *Conversation {
	return c.Add(&Connect{Name: name})
}

// ConnectWithTranslation bridges the two parties with live translation between the caller's
// language (the conversation's) and the agent's.
func (c *Conversation) ConnectWithTranslation(name, agentLanguage string) *Conversation {
	return c.Add(&Connect{Name: name, Translation: &TranslationStrategy{AgentLanguage: agentLanguage}})
}

// EnterQueue puts the caller in a call queue. Queue events follow.
func (c *Conversation) EnterQueue(name, queueID string) *Conversation {
	return c.Add(&EnterQueue{Name: name, QueueID: queueID})
}

// LeaveQueue takes the caller out of the queue they are waiting in.
func (c *Conversation) LeaveQueue(name string) *Conversation {
	return c.Add(&LeaveQueue{Name: name})
}

// RequestCallback asks the queue to call the person back on the number they are calling from.
// Add a [RequestCallback] yourself to give another number.
func (c *Conversation) RequestCallback(name string) *Conversation {
	return c.Add(&RequestCallback{Name: name})
}

// TransferToBot hands the caller to another of your bots; reason is passed along to it and may
// be empty.
func (c *Conversation) TransferToBot(name, applicationID, reason string) *Conversation {
	return c.Add(&TransferToBot{Name: name, ApplicationID: applicationID, Reason: reason})
}

// RecordMessage takes a voicemail in the conversation's language, starting at the beep. Say
// your own prompt first.
func (c *Conversation) RecordMessage(name string) *Conversation {
	return c.Add(&RecordMessage{Name: name, LanguageCode: c.Language()})
}

// End ends the conversation once everything queued before it has finished.
func (c *Conversation) End(name string) *Conversation {
	return c.Add(&EndConversation{Name: name})
}

// Add queues any action. Use this for the ones without a shortcut method, such as an
// [LLMChat], or to set options a shortcut does not take. A missing language or channel is
// filled in from the conversation.
func (c *Conversation) Add(action Action) *Conversation {
	if action == nil || reflect.ValueOf(action).IsNil() {
		c.fail(errorf("An action is required."))
		return c
	}

	switch action := action.(type) {
	case *Talk:
		action.LanguageCode = orDefault(action.LanguageCode, c.Language())
		action.ChannelType = orDefault(action.ChannelType, c.Channel)
	case *AskQuestion:
		if !c.prepareQuestion(&action.Question) {
			return c
		}
	case *AskAudio:
		if !c.prepareQuestion(&action.Question) {
			return c
		}
	case *LLMChat:
		action.ChannelType = orDefault(action.ChannelType, c.Channel)
	case *BackgroundListener:
		action.LanguageCode = orDefault(action.LanguageCode, c.Language())
	case *Connect:
		if action.Translation != nil {
			action.Translation.UserLanguage = orDefault(action.Translation.UserLanguage, c.Language())
		}
	}

	c.actions = append(c.actions, action)
	return c
}

// ResponseJSON returns the JSON body that answers the webhook call: the queued actions plus
// what changed in the variables and tags. It returns an error when a mistake was made while
// queueing or an action is missing something it needs.
func (c *Conversation) ResponseJSON() ([]byte, error) {
	if c.err != nil {
		return nil, c.err
	}
	for _, action := range c.actions {
		if missing := action.missing(); missing != "" {
			typeName := reflect.TypeOf(action).Elem().Name()
			return nil, errorf("The %s action '%s' needs %s.", typeName, action.ActionName(), missing)
		}
	}

	response := wireResponse{ConversationID: idOrZero(c.ID), Actions: list(c.actions), DataUpdates: []any{}}
	if removed := c.Variables.removedNames(); len(removed) > 0 {
		response.DataUpdates = append(response.DataUpdates, wireNames{Type: "RemoveVariables", Names: removed})
	}
	if changed := c.Variables.changed(); len(changed) > 0 {
		response.DataUpdates = append(response.DataUpdates, wireSetVariables{Type: "SetVariables", Variables: changed})
	}
	if added := c.Tags.added(); len(added) > 0 {
		response.DataUpdates = append(response.DataUpdates, wireTags{Type: "AddTags", Tags: added})
	}
	if removed := c.Tags.removed(); len(removed) > 0 {
		response.DataUpdates = append(response.DataUpdates, wireTags{Type: "RemoveTags", Tags: removed})
	}

	body, err := json.Marshal(response)
	if err != nil {
		return nil, &Error{Message: "The response could not be written.", Err: err}
	}
	return body, nil
}

func (c *Conversation) resolveChannel() ChannelType {
	if channel := c.Event.EventChannel(); channel != ChannelUnknown {
		return channel
	}

	channels := c.Primary.Channels
	switch {
	case channels.Phone != nil && channels.SMS == nil:
		return ChannelPhone
	case channels.SMS != nil && channels.Phone == nil:
		return ChannelSMS
	case channels.Chat != nil:
		return ChannelChat
	}
	return ChannelUnknown
}

// prepareQuestion fills in a question's defaults and reports whether it can be asked.
func (c *Conversation) prepareQuestion(question *Question) bool {
	question.LanguageCode = orDefault(question.LanguageCode, c.Language())
	question.ChannelType = orDefault(question.ChannelType, c.Channel)
	if question.ConnectionID != "" && question.ConnectionID != zeroID {
		return true
	}

	// A text needs no open channel: asking by SMS starts one. A call or a web chat has to exist
	// already.
	channels := c.Primary.Channels
	switch {
	case question.ChannelType == ChannelPhone && c.Channel != ChannelPhone && channels.Phone == nil:
		c.fail(errorf("There is no phone call on this conversation to ask on."))
		return false
	case question.ChannelType == ChannelChat && c.Channel != ChannelChat && channels.Chat == nil:
		c.fail(errorf("There is no web chat on this conversation; only the person can open one."))
		return false
	}
	return true
}

func (c *Conversation) fail(err error) {
	if c.err == nil {
		c.err = err
	}
}

func (c *Conversation) flag(name string) bool {
	return strings.EqualFold(c.Variables.Value(name), "true")
}

func (c *Conversation) setOrRemove(name, value string) {
	if value == "" {
		c.Variables.Remove(name)
	} else {
		c.Variables.Set(name, value)
	}
}
