package botrunner_test

import (
	"encoding/json"
	"os"
	"path/filepath"
	"reflect"
	"testing"

	botrunner "code.veloquix.com/veloquix/botrunner-sdk/go"
)

// The shared fixtures in spec/fixtures that every language's SDK is tested against.
const fixtureRoot = "../spec/fixtures"

func readFixture(t *testing.T, name string) []byte {
	t.Helper()
	data, err := os.ReadFile(filepath.Join(fixtureRoot, filepath.FromSlash(name)))
	if err != nil {
		t.Fatal(err)
	}
	return data
}

func parseJSON(t *testing.T, data []byte) any {
	t.Helper()
	var value any
	if err := json.Unmarshal(data, &value); err != nil {
		t.Fatalf("invalid JSON: %v\n%s", err, data)
	}
	return value
}

// assertMatches compares a response with its fixture as JSON, ignoring formatting and property
// order.
func assertMatches(t *testing.T, name string, actual []byte) {
	t.Helper()
	if !reflect.DeepEqual(parseJSON(t, readFixture(t, name)), parseJSON(t, actual)) {
		t.Fatalf("%s differs.\nActual: %s", name, actual)
	}
}

func conversation(t *testing.T, name string, options *botrunner.ParseOptions) *botrunner.Conversation {
	t.Helper()
	c, err := botrunner.ParseConversation(readFixture(t, name), options)
	if err != nil {
		t.Fatal(err)
	}
	return c
}

func chat(t *testing.T) *botrunner.Conversation {
	return conversation(t, "requests/chat-answer.json", nil)
}

func call(t *testing.T) *botrunner.Conversation {
	return conversation(t, "requests/call-received.json", nil)
}

func response(t *testing.T, c *botrunner.Conversation) []byte {
	t.Helper()
	body, err := c.ResponseJSON()
	if err != nil {
		t.Fatal(err)
	}
	return body
}

func equal[T any](t *testing.T, want, got T) {
	t.Helper()
	if !reflect.DeepEqual(want, got) {
		t.Fatalf("want %#v, got %#v", want, got)
	}
}
