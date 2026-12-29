package botrunner

import (
	"bytes"
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"net/http"
	"net/url"
	"strings"
	"sync"
	"time"
)

const (
	// DefaultOutboundCallsEndpoint is where calls are started unless
	// [OutboundCallsOptions.Endpoint] says otherwise.
	DefaultOutboundCallsEndpoint = "https://omni-ingress.live.veloquix.com"

	// DefaultOutboundCallsAuthority is where application tokens come from unless
	// [OutboundCallsOptions.Authority] says otherwise.
	DefaultOutboundCallsAuthority = "https://auth.veloquix.com"
)

// OutboundCallsOptions say how [OutboundCalls] reaches Veloquix, and as which application.
type OutboundCallsOptions struct {
	// AccountID is your Veloquix account id.
	AccountID string

	// ApplicationID is your bot's application id.
	ApplicationID string

	// ClientID is your application's client id, from the portal.
	ClientID string

	// ClientSecret is your application's client secret. Keep it in your server's secret store.
	ClientSecret string

	// TokenProvider, instead of ClientID and ClientSecret, is your own way of getting an
	// application token.
	TokenProvider func(ctx context.Context) (string, error)

	// Endpoint is where calls are started. Leave this alone unless Veloquix tells you
	// otherwise; empty means [DefaultOutboundCallsEndpoint].
	Endpoint string

	// Authority is where application tokens come from. Leave this alone unless Veloquix tells
	// you otherwise; empty means [DefaultOutboundCallsAuthority].
	Authority string

	// HTTPClient sends the requests; nil means a client that gives up after fifteen seconds.
	HTTPClient *http.Client
}

// OutboundCall is a call for the bot to place.
type OutboundCall struct {
	// To is the number to call, in E.164 form.
	To string
	// From is the caller ID: one of the bot's own voice numbers, in E.164 form.
	From string
	// Timeout is how long to let it ring, in whole seconds from 1 to 120; keep it short enough
	// to stay out of voicemail. Zero means 30 seconds.
	Timeout time.Duration
	// SkipAnsweringMachineDetection reports the call as started as soon as it is answered. Left
	// false, Veloquix works out whether a person or a machine picked up first.
	SkipAnsweringMachineDetection bool
	// ActionName is the action name your handler sees for this dial. Optional.
	ActionName string
}

// StartedCall is a dial that is under way. Nothing has been answered yet: your handler receives
// [OutboundCallStarted] or [ConnectionMissed] next, under this conversation.
type StartedCall struct {
	ConversationID string
	// ConnectionID is the connection the phone call belongs to once it is answered.
	ConnectionID string
}

// OutboundCallError is returned when Veloquix did not start the call, or could not be reached.
// The message says which and why. It unwraps to an [*Error], and from there to the underlying
// cause, so [errors.As] finds either.
type OutboundCallError struct {
	// Status is the HTTP status Veloquix answered with, or 0 when it did not answer.
	Status  int
	Message string
	// Err holds the underlying cause when there is one.
	Err error
}

// Error returns the message.
func (e *OutboundCallError) Error() string { return e.Message }

// Unwrap returns the same failure as an [*Error].
func (e *OutboundCallError) Unwrap() error { return &Error{Message: e.Message, Err: e.Err} }

// OutboundCalls starts a phone call from your own code when no conversation is open: a reminder
// at nine, an alert when a job fails. (Inside a conversation, queue an [OutboundDial] action
// instead.) The bot calls [OutboundCall.To] from one of its own numbers, and everything that
// follows reaches your handler like any other conversation. Outbound calling must be enabled for
// the application. Create one with [NewOutboundCalls] and keep it: it is safe for concurrent
// use, and holds the application's token between calls.
type OutboundCalls struct {
	options   OutboundCallsOptions
	url       string
	authority string
	client    *http.Client

	mu      sync.Mutex
	token   string
	expires time.Time
}

// NewOutboundCalls returns a client for the given options, or an [*OutboundCallError] saying
// what they are missing.
func NewOutboundCalls(options OutboundCallsOptions) (*OutboundCalls, error) {
	if strings.TrimSpace(options.AccountID) == "" || strings.TrimSpace(options.ApplicationID) == "" {
		return nil, &OutboundCallError{Message: "Set AccountID and ApplicationID: the bot that places the call."}
	}
	if options.TokenProvider == nil && (strings.TrimSpace(options.ClientID) == "" || strings.TrimSpace(options.ClientSecret) == "") {
		return nil, &OutboundCallError{Message: "Set ClientID and ClientSecret, from the application's page in the portal (or TokenProvider)."}
	}

	endpoint := options.Endpoint
	if strings.TrimSpace(endpoint) == "" {
		endpoint = DefaultOutboundCallsEndpoint
	}
	authority := options.Authority
	if strings.TrimSpace(authority) == "" {
		authority = DefaultOutboundCallsAuthority
	}
	client := options.HTTPClient
	if client == nil {
		client = &http.Client{Timeout: 15 * time.Second}
	}
	return &OutboundCalls{
		options: options,
		url: strings.TrimRight(endpoint, "/") + "/v1/accounts/" + escapeSegment(strings.TrimSpace(options.AccountID)) +
			"/applications/" + escapeSegment(strings.TrimSpace(options.ApplicationID)) + "/outbound/calls",
		authority: strings.TrimRight(authority, "/"),
		client:    client,
	}, nil
}

// Start starts the call and returns as soon as it is ringing out, not when it is answered. The
// error is an [*OutboundCallError] when Veloquix did not start the call, or could not be reached.
func (c *OutboundCalls) Start(ctx context.Context, call OutboundCall) (*StartedCall, error) {
	if strings.TrimSpace(call.To) == "" || strings.TrimSpace(call.From) == "" {
		return nil, &OutboundCallError{Message: "To and From are both required: the number to call, and the bot's number to call from."}
	}

	asked := struct {
		To      string `json:"to"`
		From    string `json:"from"`
		Timeout int    `json:"timeout"`
		UseAMD  bool   `json:"useAMD"`
		Name    string `json:"name,omitempty"`
	}{To: call.To, From: call.From, Timeout: seconds(call.Timeout, 30), UseAMD: !call.SkipAnsweringMachineDetection}
	if strings.TrimSpace(call.ActionName) != "" {
		asked.Name = call.ActionName
	}
	body, err := json.Marshal(asked)
	if err != nil {
		return nil, &OutboundCallError{Message: "The call could not be written as JSON: " + err.Error(), Err: err}
	}

	status, text, err := c.post(ctx, body, false)
	if err == nil && status == http.StatusUnauthorized {
		// The token may have been revoked or outlived its welcome: once more with a new one.
		status, text, err = c.post(ctx, body, true)
	}
	if err != nil {
		return nil, err
	}

	switch status {
	case http.StatusOK, http.StatusAccepted:
		started := jsonObject(text)
		conversation, _ := started["conversationId"].(string)
		if conversation == "" {
			return nil, &OutboundCallError{Status: status, Message: "Veloquix answered without a conversation."}
		}
		connection, _ := started["connectionId"].(string)
		return &StartedCall{ConversationID: conversation, ConnectionID: connection}, nil
	case http.StatusBadRequest:
		return nil, &OutboundCallError{Status: status, Message: "Veloquix did not start the call (400): " + clip(text)}
	case http.StatusUnauthorized:
		return nil, &OutboundCallError{Status: status, Message: "Veloquix refused the application's token (401). Check the client id and secret."}
	case http.StatusForbidden:
		return nil, &OutboundCallError{Status: status, Message: "Veloquix refused the call (403): the client id and secret belong to a different application than AccountID and ApplicationID name."}
	case http.StatusServiceUnavailable:
		return nil, &OutboundCallError{Status: status, Message: "Veloquix could not start the call right now (503). Try again shortly."}
	default:
		return nil, &OutboundCallError{Status: status, Message: fmt.Sprintf("Starting the call failed (%d): %s", status, clip(text))}
	}
}

func (c *OutboundCalls) post(ctx context.Context, body []byte, fresh bool) (int, string, error) {
	token, err := c.bearer(ctx, fresh)
	if err != nil {
		return 0, "", err
	}
	request, err := http.NewRequestWithContext(ctx, http.MethodPost, c.url, bytes.NewReader(body))
	if err != nil {
		return 0, "", &OutboundCallError{Message: "The request could not be built: " + err.Error(), Err: err}
	}
	request.Header.Set("Authorization", "Bearer "+token)
	request.Header.Set("Content-Type", "application/json; charset=utf-8")
	request.Header.Set("Accept", "application/json")
	return c.send(request)
}

func (c *OutboundCalls) bearer(ctx context.Context, fresh bool) (string, error) {
	if c.options.TokenProvider != nil {
		token, err := c.options.TokenProvider(ctx)
		if err != nil {
			var already *OutboundCallError
			if errors.As(err, &already) {
				return "", err
			}
			return "", &OutboundCallError{Message: "The token provider failed: " + err.Error(), Err: err}
		}
		return token, nil
	}

	c.mu.Lock()
	defer c.mu.Unlock()
	if !fresh && c.token != "" && time.Now().Before(c.expires) {
		return c.token, nil
	}
	c.token = ""

	form := url.Values{
		"grant_type":    {"client_credentials"},
		"client_id":     {c.options.ClientID},
		"client_secret": {c.options.ClientSecret},
	}
	request, err := http.NewRequestWithContext(ctx, http.MethodPost, c.authority+"/connect/token", strings.NewReader(form.Encode()))
	if err != nil {
		return "", &OutboundCallError{Message: "The token request could not be built: " + err.Error(), Err: err}
	}
	request.Header.Set("Content-Type", "application/x-www-form-urlencoded")
	request.Header.Set("Accept", "application/json")
	status, text, err := c.send(request)
	if err != nil {
		return "", err
	}

	granted := jsonObject(text)
	token, _ := granted["access_token"].(string)
	if status != http.StatusOK || token == "" {
		why, _ := granted["error_description"].(string)
		if why == "" {
			why, _ = granted["error"].(string)
		}
		if why == "" {
			why = clip(text)
		}
		return "", &OutboundCallError{Status: status, Message: fmt.Sprintf("Veloquix would not issue a token for the application (%d): %s", status, why)}
	}
	lifetime, ok := granted["expires_in"].(float64)
	if !ok {
		lifetime = 300
	}
	// Renewed a minute early, so a token is never used in its last moments.
	c.token, c.expires = token, time.Now().Add(time.Duration(max(lifetime-60, 0))*time.Second)
	return token, nil
}

func (c *OutboundCalls) send(request *http.Request) (int, string, error) {
	response, err := c.client.Do(request)
	if err != nil {
		origin := request.URL.Scheme + "://" + request.URL.Host
		return 0, "", &OutboundCallError{Message: "Veloquix could not be reached at " + origin + ": " + err.Error(), Err: err}
	}
	defer response.Body.Close()
	text, err := io.ReadAll(io.LimitReader(response.Body, 1<<20))
	if err != nil {
		return 0, "", &OutboundCallError{Status: response.StatusCode, Message: "The answer from Veloquix could not be read: " + err.Error(), Err: err}
	}
	return response.StatusCode, string(text), nil
}

// jsonObject reads text as a JSON object. Anything else comes back empty, never nil.
func jsonObject(text string) map[string]any {
	parsed := map[string]any{}
	if err := json.Unmarshal([]byte(text), &parsed); err != nil || parsed == nil {
		return map[string]any{}
	}
	return parsed
}

// clip trims text and keeps its first 300 characters, enough to say why without repeating a page.
func clip(text string) string {
	text = strings.TrimSpace(text)
	if characters := []rune(text); len(characters) > 300 {
		return string(characters[:300])
	}
	return text
}
