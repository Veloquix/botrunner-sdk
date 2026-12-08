package botrunner

import (
	"encoding/json"
	"fmt"
	"slices"
	"strconv"
	"strings"
)

// Variables are the conversation's variables: named text values that BotRunner keeps for the
// life of the conversation and hands back on every event. Read and write them freely; the SDK
// works out what changed and reports it with your response.
type Variables struct {
	original      map[string]wireVariable
	originalNames []string
	current       map[string]wireVariable
	names         []string
}

// VariableOptions are the flags of a variable. A sensitive value is kept out of transcripts and
// logs; ShareWithAgent shows it to a human agent the conversation is handed to (never when
// sensitive).
type VariableOptions struct {
	Sensitive      bool
	ShareWithAgent bool
}

func newVariables(wire wireVariables) *Variables {
	v := &Variables{
		original:      make(map[string]wireVariable, len(wire.byName)),
		originalNames: slices.Clone(wire.names),
		current:       make(map[string]wireVariable, len(wire.byName)),
		names:         slices.Clone(wire.names),
	}
	for name, variable := range wire.byName {
		v.original[name] = variable
		v.current[name] = variable
	}
	return v
}

// Get returns a value and whether it is set.
func (v *Variables) Get(name string) (string, bool) {
	variable, ok := v.current[name]
	return variable.Value, ok
}

// Value returns a value, or the empty string when it is not set.
func (v *Variables) Value(name string) string { return v.current[name].Value }

// Has reports whether the variable is set.
func (v *Variables) Has(name string) bool {
	_, ok := v.current[name]
	return ok
}

// Len returns how many variables are set.
func (v *Variables) Len() int { return len(v.current) }

// Names returns the names of the variables that are set.
func (v *Variables) Names() []string { return slices.Clone(v.names) }

// All returns a copy of every variable's value by name.
func (v *Variables) All() map[string]string {
	all := make(map[string]string, len(v.current))
	for name, variable := range v.current {
		all[name] = variable.Value
	}
	return all
}

// Set sets a value. A variable that already exists keeps its sensitive and share-with-agent
// flags; use [Variables.SetWithOptions] to choose them.
func (v *Variables) Set(name, value string) {
	variable, ok := v.current[name]
	if !ok {
		v.names = append(v.names, name)
	}
	variable.Value = value
	v.current[name] = variable
}

// SetWithOptions sets a value together with its flags, replacing any flags it had.
func (v *Variables) SetWithOptions(name, value string, options VariableOptions) {
	if !v.Has(name) {
		v.names = append(v.names, name)
	}
	v.current[name] = wireVariable{Value: value, IsSensitive: options.Sensitive, AvailableToAgent: options.ShareWithAgent}
}

// SetInt sets a whole number, stored as plain text such as "3".
func (v *Variables) SetInt(name string, value int) { v.Set(name, strconv.Itoa(value)) }

// SetFloat sets a number, stored as plain text such as "1.5".
func (v *Variables) SetFloat(name string, value float64) {
	v.Set(name, strconv.FormatFloat(value, 'g', -1, 64))
}

// SetBool sets a flag, stored as "true" or "false".
func (v *Variables) SetBool(name string, value bool) { v.Set(name, strconv.FormatBool(value)) }

// SetJSON sets a value of any type, stored as JSON. Read it back with [Variables.JSON].
func (v *Variables) SetJSON(name string, value any) error {
	text, err := json.Marshal(value)
	if err != nil {
		return &Error{Message: fmt.Sprintf("The variable '%s' could not be written as JSON.", name), Err: err}
	}
	v.Set(name, string(text))
	return nil
}

// Remove deletes a variable and reports whether it was set.
func (v *Variables) Remove(name string) bool {
	if !v.Has(name) {
		return false
	}
	delete(v.current, name)
	v.names = slices.DeleteFunc(v.names, func(existing string) bool { return existing == name })
	return true
}

// Int returns a value read as a whole number, and whether it was set and readable.
func (v *Variables) Int(name string) (int, bool) {
	text, ok := v.Get(name)
	if !ok {
		return 0, false
	}
	number, err := strconv.Atoi(strings.TrimSpace(text))
	return number, err == nil
}

// Float returns a value read as a number, and whether it was set and readable.
func (v *Variables) Float(name string) (float64, bool) {
	text, ok := v.Get(name)
	if !ok {
		return 0, false
	}
	number, err := strconv.ParseFloat(strings.TrimSpace(text), 64)
	return number, err == nil
}

// Bool returns a value read as "true" or "false" in any case, and whether it was set and
// readable.
func (v *Variables) Bool(name string) (bool, bool) {
	text, ok := v.Get(name)
	if !ok {
		return false, false
	}
	switch text = strings.TrimSpace(text); {
	case strings.EqualFold(text, "true"):
		return true, true
	case strings.EqualFold(text, "false"):
		return false, true
	}
	return false, false
}

// JSON reads a value stored as JSON into the value pointed to by into. It returns [ErrNotSet]
// when the variable has no value.
func (v *Variables) JSON(name string, into any) error {
	text, ok := v.Get(name)
	if !ok {
		return ErrNotSet
	}
	if err := json.Unmarshal([]byte(text), into); err != nil {
		return &Error{Message: fmt.Sprintf("The variable '%s' could not be read as JSON.", name), Err: err}
	}
	return nil
}

// IsSensitive reports whether the variable is kept out of transcripts and logs.
func (v *Variables) IsSensitive(name string) bool { return v.current[name].IsSensitive }

// IsSharedWithAgent reports whether the variable is shown to a human agent on handoff.
func (v *Variables) IsSharedWithAgent(name string) bool { return v.current[name].AvailableToAgent }

func (v *Variables) removedNames() []string {
	var removed []string
	for _, name := range v.originalNames {
		if !v.Has(name) {
			removed = append(removed, name)
		}
	}
	return removed
}

func (v *Variables) changed() map[string]wireVariable {
	changed := map[string]wireVariable{}
	for name, variable := range v.current {
		if before, existed := v.original[name]; !existed || before != variable {
			changed[name] = variable
		}
	}
	return changed
}
