package botrunner

import "time"

// Internals the tests in package botrunner_test need.
var (
	OpenSecret  = openSecret
	DecodeEvent = decodeEvent
)

// SetClock replaces the clock the bot checks tokens against.
func (b *Bot) SetClock(now func() time.Time) { b.tokens.now = now }
