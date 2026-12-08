package botrunner

import "strings"

// Sender is who is on the other end of a web chat, email or text conversation, refreshed from
// every message they send. The identity members are only filled in when IsVerified is true;
// everything else is supplied by the sender and proves nothing about who they are.
type Sender struct {
	variables *Variables
}

// IsVerified is true when the message carried an identity that was verified before it reached
// the bot.
func (s Sender) IsVerified() bool {
	return strings.EqualFold(s.variables.Value(varUserVerified), "true")
}

// ID returns the verified user's id.
func (s Sender) ID() string { return s.variables.Value(varUserID) }

// Name returns the verified user's name.
func (s Sender) Name() string { return s.variables.Value(varUserName) }

// Email returns the verified user's email address.
func (s Sender) Email() string { return s.variables.Value(varUserEmail) }

// Phone returns the verified user's phone number.
func (s Sender) Phone() string { return s.variables.Value(varUserPhone) }

// Locale returns the verified user's locale.
func (s Sender) Locale() string { return s.variables.Value(varUserLocale) }

// Attribute returns one of the verified user's extra attributes, or the empty string.
func (s Sender) Attribute(name string) string {
	return s.variables.Value(varUserAttributePrefix + name)
}

// Channel returns how the message arrived, e.g. "webchat", "email", "sms".
func (s Sender) Channel() string { return s.variables.Value(varSenderChannel) }

// Address returns where the message came from: the email address, the phone number, or the web
// chat's id.
func (s Sender) Address() string { return s.variables.Value(varSenderAddress) }

// Subject returns the email subject, when there is one.
func (s Sender) Subject() string { return s.variables.Value(varSenderSubject) }

// Code returns the code the person typed in before the chat opened, when the chat asked for one.
func (s Sender) Code() string { return s.variables.Value(varSenderCode) }

// PageURL returns the page the web chat was opened on, without query string.
func (s Sender) PageURL() string { return s.variables.Value(varPageURL) }

// PageSource returns the source of the page the web chat was opened on.
func (s Sender) PageSource() string { return s.variables.Value(varPageSource) }

// PagePath returns the path of the page the web chat was opened on.
func (s Sender) PagePath() string { return s.variables.Value(varPagePath) }
