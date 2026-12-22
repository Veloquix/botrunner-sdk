package botrunner

import (
	"context"
	"time"
)

// VeloquixAuthority is the certificate authority the SDK ships.
const VeloquixAuthority = veloquixAuthority

// Internals the tests in package botrunner_test need.
var (
	OpenSecret  = openSecret
	DecodeEvent = decodeEvent
)

// SetClock replaces the clock the bot checks tokens against.
func (b *Bot) SetClock(now func() time.Time) { b.tokens.now = now }

// SetCertificateAuthority replaces the authority that vouches for the certificates tokens carry.
func (b *Bot) SetCertificateAuthority(pem string) { b.tokens.authority = parseAuthority(pem) }

// AcceptsToken reports whether the bot accepts an Authorization header.
func (b *Bot) AcceptsToken(ctx context.Context, authorization string) bool {
	caller, err := b.tokens.validate(ctx, authorization)
	return caller != nil && err == nil
}
