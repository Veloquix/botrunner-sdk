package botrunner

import "time"

// Connection is one party in the conversation: the person who reached the bot, or someone the
// bot dialed.
type Connection struct {
	ID       string
	Channels Channels
}

// Channels are the channels open on a connection; a channel that is not open is nil.
type Channels struct {
	Phone *PhoneChannel `json:"phone"`
	SMS   *SMSChannel   `json:"sms"`
	Chat  *ChatChannel  `json:"chat"`
}

// PhoneChannel is a phone call on a connection.
type PhoneChannel struct {
	UserNumber string `json:"userNumber"`
	BotNumber  string `json:"botNumber"`
	// IsOutbound is true when the bot placed the call.
	IsOutbound     bool       `json:"isOutbound"`
	MayBeJunk      bool       `json:"mayBeJunk"`
	ChannelStarted time.Time  `json:"channelStarted"`
	ChannelEnded   *time.Time `json:"channelEnded"`
}

// SMSChannel is a text message exchange on a connection.
type SMSChannel struct {
	UserNumber     string     `json:"userNumber"`
	BotNumber      string     `json:"botNumber"`
	IsOutbound     bool       `json:"isOutbound"`
	ChannelStarted time.Time  `json:"channelStarted"`
	ChannelEnded   *time.Time `json:"channelEnded"`
}

// ChatChannel is a web chat on a connection.
type ChatChannel struct {
	// Origin is the site the chat was opened from.
	Origin         string     `json:"origin"`
	ChannelStarted time.Time  `json:"channelStarted"`
	ChannelEnded   *time.Time `json:"channelEnded"`
}

// TranscriptLine is one line of what has been said in the conversation.
type TranscriptLine struct {
	ConnectionID string      `json:"connectionId"`
	ChannelType  ChannelType `json:"channelType"`
	// Action is the name of the action that produced the line.
	Action       string `json:"action"`
	LanguageCode string `json:"languageCode"`
	Text         string `json:"text"`
	// ParseInfo is how BotRunner interpreted the line, when it did.
	ParseInfo string    `json:"parseInfo"`
	Speaker   Speaker   `json:"speaker"`
	Timestamp time.Time `json:"timestamp"`
	// Chat is the LLM chat the line belongs to, if any.
	Chat string `json:"chat"`
}

// CustomerHistory is what is known about the person from earlier conversations. It is only
// present when the application remembers conversations.
type CustomerHistory struct {
	// Customer is the customer on file, or nil when the contact is new.
	Customer *KnownCustomer `json:"customer"`
	// Conversations are their most recent remembered conversations, newest first.
	Conversations []PastConversation `json:"conversations"`
}

// KnownCustomer is a customer on file from earlier conversations.
type KnownCustomer struct {
	ID   int64  `json:"id"`
	Name string `json:"name"`
	// CustomIdentifier is your own identifier for this person, when you set one.
	CustomIdentifier string `json:"customIdentifier"`
	PhoneNumber      string `json:"phoneNumber"`
	Email            string `json:"email"`
	TextingAllowed   bool   `json:"textingAllowed"`
}

// PastConversation is an earlier conversation with the same person.
type PastConversation struct {
	ConversationID string `json:"conversationId"`
	// ApplicationID says which of the account's bots ran it.
	ApplicationID string     `json:"applicationId"`
	Channels      []string   `json:"channels"`
	Started       time.Time  `json:"started"`
	Ended         *time.Time `json:"ended"`
	// Summary is a summary of what was said, with sensitive values left out.
	Summary string `json:"summary"`
	// ClientDetails are the notes your bot stored with
	// [Conversation.SetCustomerHistoryDetails] that time.
	ClientDetails string `json:"clientDetails"`
}

// File is a file attached to the application.
type File struct {
	Path        string
	ContentType string
	Content     []byte
}

// Text returns the content decoded as UTF-8 text.
func (f *File) Text() string { return string(f.Content) }
