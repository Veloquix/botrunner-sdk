package botrunner_test

import (
	"context"
	"encoding/json"
	"errors"
	"io"
	"net/http"
	"os"
	"strings"
	"testing"

	botrunner "code.veloquix.com/veloquix/botrunner-sdk/go"
)

type fixtureKeys struct {
	keys    []byte
	fetches int
}

func (f *fixtureKeys) RoundTrip(request *http.Request) (*http.Response, error) {
	f.fetches++
	if request.URL.String() != "https://auth.veloquix.com/.well-known/jwks" {
		return nil, errors.New("unexpected key URL " + request.URL.String())
	}
	return &http.Response{StatusCode: http.StatusOK, Body: io.NopCloser(strings.NewReader(string(f.keys))), Request: request}, nil
}

// TestSharedTokens runs the cases in spec/fixtures/tokens.json: which tokens are accepted, and on
// what evidence.
func TestSharedTokens(t *testing.T) {
	var fixture struct {
		Authority string
		Keys      json.RawMessage
		Cases     []struct {
			Name         string
			Accepted     bool
			MayFetchKeys bool
			Token        string
		}
	}
	if err := json.Unmarshal(readFixture(t, "tokens.json"), &fixture); err != nil {
		t.Fatal(err)
	}

	for _, entry := range fixture.Cases {
		t.Run(entry.Name, func(t *testing.T) {
			keys := &fixtureKeys{keys: fixture.Keys}
			bot, err := botrunner.New(botrunner.Options{
				AccountID: "1001", ApplicationID: "app-1", HTTPClient: &http.Client{Transport: keys},
			})
			if err != nil {
				t.Fatal(err)
			}
			bot.SetCertificateAuthority(fixture.Authority)

			equal(t, entry.Accepted, bot.AcceptsToken(context.Background(), "Bearer "+entry.Token))
			equal(t, entry.MayFetchKeys, keys.fetches > 0)
		})
	}
}

func TestShipsTheAuthorityInTheSpec(t *testing.T) {
	want, err := os.ReadFile("../spec/ca.crt")
	if err != nil {
		t.Fatal(err)
	}
	equal(t, strings.TrimSpace(string(want)), strings.TrimSpace(botrunner.VeloquixAuthority))
}
