package botrunner

import (
	"errors"
	"fmt"
)

// Error is returned when the SDK is misconfigured or misused, or when BotRunner refuses a request.
// Err holds the underlying cause when there is one.
type Error struct {
	Message string
	Err     error
}

// Error returns the message.
func (e *Error) Error() string { return e.Message }

// Unwrap returns the underlying cause, if any.
func (e *Error) Unwrap() error { return e.Err }

// ErrNotSet is returned by [Variables.JSON] when the variable has no value.
var ErrNotSet = errors.New("botrunner: the variable is not set")

func errorf(format string, args ...any) *Error {
	return &Error{Message: fmt.Sprintf(format, args...)}
}
