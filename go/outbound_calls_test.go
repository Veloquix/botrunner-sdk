package botrunner_test

import (
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"net/http"
	"net/url"
	"strings"
	"testing"
	"time"

	botrunner "code.veloquix.com/veloquix/botrunner-sdk/go"
)

// Starting a call from your own code, against spec/fixtures/outbound-calls.json: what is sent,
// what each answer becomes, and how the application's token is fetched and kept.

const (
	callsEndpoint  = "https://calls.example"
	callsAuthority = "https://auth.example"
)

type outboundCallSpec struct {
	Name                   string
	To                     string
	From                   string
	TimeoutSeconds         *int
	DetectAnsweringMachine *bool
	ActionName             string
	Body                   json.RawMessage
}

type outboundAnswerSpec struct {
	Name           string
	Status         int
	Body           string
	ConversationID string
	ConnectionID   string
	ErrorStatus    *int
	ErrorContains  string
}

type outboundCallsSpec struct {
	AccountID     string
	ApplicationID string
	ClientID      string
	ClientSecret  string
	TokenPath     string
	TokenForm     map[string]string
	Path          string
	Calls         []outboundCallSpec
	Answers       []outboundAnswerSpec
}

func outboundSpec(t *testing.T) outboundCallsSpec {
	t.Helper()
	var spec outboundCallsSpec
	if err := json.Unmarshal(readFixture(t, "outbound-calls.json"), &spec); err != nil {
		t.Fatal(err)
	}
	if len(spec.Calls) == 0 || len(spec.Answers) == 0 {
		t.Fatal("outbound-calls.json has no calls or no answers")
	}
	return spec
}

func (s outboundCallSpec) call() botrunner.OutboundCall {
	call := botrunner.OutboundCall{To: s.To, From: s.From, ActionName: s.ActionName}
	if s.TimeoutSeconds != nil {
		call.Timeout = time.Duration(*s.TimeoutSeconds) * time.Second
	}
	if s.DetectAnsweringMachine != nil {
		call.SkipAnsweringMachineDetection = !*s.DetectAnsweringMachine
	}
	return call
}

type sentCall struct {
	url           string
	authorization string
	body          []byte
}

type tokenRequest struct {
	url  string
	body string
}

// outboundVeloquix stands in for Veloquix: it issues numbered tokens and answers the call route
// with what the test set.
type outboundVeloquix struct {
	status           int
	body             string
	tokenStatus      int
	tokenBody        string
	refuseFirstToken bool
	calls            []sentCall
	tokenRequests    []tokenRequest
}

func newOutboundVeloquix(spec outboundCallsSpec) *outboundVeloquix {
	return &outboundVeloquix{status: spec.Answers[0].Status, body: spec.Answers[0].Body, tokenStatus: http.StatusOK}
}

func (v *outboundVeloquix) RoundTrip(request *http.Request) (*http.Response, error) {
	var body []byte
	if request.Body != nil {
		var err error
		if body, err = io.ReadAll(request.Body); err != nil {
			return nil, err
		}
	}
	target := request.URL.String()
	if strings.HasPrefix(target, callsAuthority) {
		v.tokenRequests = append(v.tokenRequests, tokenRequest{url: target, body: string(body)})
		granted := v.tokenBody
		if granted == "" {
			granted = fmt.Sprintf(`{"access_token":"token-%d","expires_in":3600}`, len(v.tokenRequests))
		}
		return outboundAnswer(request, v.tokenStatus, granted), nil
	}

	v.calls = append(v.calls, sentCall{url: target, authorization: request.Header.Get("Authorization"), body: body})
	if v.refuseFirstToken && len(v.calls) == 1 {
		return outboundAnswer(request, http.StatusUnauthorized, ""), nil
	}
	return outboundAnswer(request, v.status, v.body), nil
}

func outboundAnswer(request *http.Request, status int, body string) *http.Response {
	return &http.Response{StatusCode: status, Body: io.NopCloser(strings.NewReader(body)), Header: http.Header{}, Request: request}
}

func callsFor(t *testing.T, spec outboundCallsSpec, veloquix http.RoundTripper) *botrunner.OutboundCalls {
	t.Helper()
	calls, err := botrunner.NewOutboundCalls(botrunner.OutboundCallsOptions{
		AccountID:     spec.AccountID,
		ApplicationID: spec.ApplicationID,
		ClientID:      spec.ClientID,
		ClientSecret:  spec.ClientSecret,
		Endpoint:      callsEndpoint,
		Authority:     callsAuthority,
		HTTPClient:    &http.Client{Transport: veloquix},
	})
	if err != nil {
		t.Fatal(err)
	}
	return calls
}

func outboundCallError(t *testing.T, err error) *botrunner.OutboundCallError {
	t.Helper()
	var refused *botrunner.OutboundCallError
	if !errors.As(err, &refused) {
		t.Fatalf("want an *OutboundCallError, got %#v", err)
	}
	return refused
}

func TestEachOutboundCallIsSentAsTheFixtureSays(t *testing.T) {
	spec := outboundSpec(t)
	for _, entry := range spec.Calls {
		t.Run(entry.Name, func(t *testing.T) {
			veloquix := newOutboundVeloquix(spec)
			if _, err := callsFor(t, spec, veloquix).Start(context.Background(), entry.call()); err != nil {
				t.Fatal(err)
			}

			equal(t, 1, len(veloquix.calls))
			sent := veloquix.calls[0]
			equal(t, callsEndpoint+spec.Path, sent.url)
			equal(t, "Bearer token-1", sent.authorization)
			equal(t, parseJSON(t, entry.Body), parseJSON(t, sent.body))
		})
	}
}

func TestEachOutboundAnswerBecomesWhatTheFixtureSays(t *testing.T) {
	spec := outboundSpec(t)
	for _, answer := range spec.Answers {
		t.Run(answer.Name, func(t *testing.T) {
			veloquix := newOutboundVeloquix(spec)
			veloquix.status, veloquix.body = answer.Status, answer.Body
			started, err := callsFor(t, spec, veloquix).Start(context.Background(), spec.Calls[0].call())

			if answer.ErrorStatus == nil {
				if err != nil {
					t.Fatal(err)
				}
				equal(t, answer.ConversationID, started.ConversationID)
				equal(t, answer.ConnectionID, started.ConnectionID)
				return
			}

			refused := outboundCallError(t, err)
			equal(t, *answer.ErrorStatus, refused.Status)
			if !strings.Contains(refused.Error(), answer.ErrorContains) {
				t.Fatalf("want a message containing %q, got %q", answer.ErrorContains, refused.Error())
			}
			if started != nil {
				t.Fatalf("want no started call, got %#v", started)
			}
		})
	}
}

func TestOutboundTokenIsAskedForOnceAsTheFixtureSaysAndKept(t *testing.T) {
	spec := outboundSpec(t)
	veloquix := newOutboundVeloquix(spec)
	calls := callsFor(t, spec, veloquix)
	for range 2 {
		if _, err := calls.Start(context.Background(), spec.Calls[0].call()); err != nil {
			t.Fatal(err)
		}
	}

	equal(t, 1, len(veloquix.tokenRequests))
	asked := veloquix.tokenRequests[0]
	equal(t, callsAuthority+spec.TokenPath, asked.url)
	form, err := url.ParseQuery(asked.body)
	if err != nil {
		t.Fatal(err)
	}
	equal(t, len(spec.TokenForm), len(form))
	for field, value := range spec.TokenForm {
		equal(t, value, form.Get(field))
	}
	equal(t, 2, len(veloquix.calls))
	equal(t, "Bearer token-1", veloquix.calls[1].authorization)
}

func TestARefusedOutboundTokenIsReplacedOnceThenTheCallGoesThrough(t *testing.T) {
	spec := outboundSpec(t)
	veloquix := newOutboundVeloquix(spec)
	veloquix.refuseFirstToken = true
	started, err := callsFor(t, spec, veloquix).Start(context.Background(), spec.Calls[0].call())
	if err != nil {
		t.Fatal(err)
	}

	equal(t, spec.Answers[0].ConversationID, started.ConversationID)
	equal(t, 2, len(veloquix.tokenRequests))
	equal(t, 2, len(veloquix.calls))
	equal(t, "Bearer token-1", veloquix.calls[0].authorization)
	equal(t, "Bearer token-2", veloquix.calls[1].authorization)
}

func TestAnOutboundTokenThatIsNeverAcceptedIsAnErrorNotALoop(t *testing.T) {
	spec := outboundSpec(t)
	veloquix := newOutboundVeloquix(spec)
	veloquix.status, veloquix.body = http.StatusUnauthorized, ""
	_, err := callsFor(t, spec, veloquix).Start(context.Background(), spec.Calls[0].call())

	equal(t, http.StatusUnauthorized, outboundCallError(t, err).Status)
	equal(t, 2, len(veloquix.calls))
}

func TestNoOutboundTokenIssuedSaysWhy(t *testing.T) {
	spec := outboundSpec(t)
	veloquix := newOutboundVeloquix(spec)
	veloquix.tokenStatus = http.StatusBadRequest
	veloquix.tokenBody = `{"error":"invalid_client","error_description":"Unknown client."}`
	_, err := callsFor(t, spec, veloquix).Start(context.Background(), spec.Calls[0].call())

	refused := outboundCallError(t, err)
	equal(t, http.StatusBadRequest, refused.Status)
	if !strings.Contains(refused.Error(), "Unknown client.") {
		t.Fatalf("want the reason the token was refused, got %q", refused.Error())
	}
	equal(t, 0, len(veloquix.calls))
}

func TestWhatOutboundCallsIsMissingIsSaidBeforeAnythingIsSent(t *testing.T) {
	_, err := botrunner.NewOutboundCalls(botrunner.OutboundCallsOptions{ClientID: "a", ClientSecret: "b"})
	equal(t, 0, outboundCallError(t, err).Status)

	_, err = botrunner.NewOutboundCalls(botrunner.OutboundCallsOptions{AccountID: "7", ApplicationID: "x"})
	equal(t, 0, outboundCallError(t, err).Status)
}

func TestAnOutboundCallWithoutBothNumbersIsNeverSent(t *testing.T) {
	spec := outboundSpec(t)
	veloquix := newOutboundVeloquix(spec)
	_, err := callsFor(t, spec, veloquix).Start(context.Background(), botrunner.OutboundCall{To: "+12145550100"})

	outboundCallError(t, err)
	equal(t, 0, len(veloquix.calls))
	equal(t, 0, len(veloquix.tokenRequests))
}

type unreachable struct{ cause error }

func (u unreachable) RoundTrip(*http.Request) (*http.Response, error) { return nil, u.cause }

func TestAnUnreachableVeloquixIsAnErrorWithNoStatus(t *testing.T) {
	spec := outboundSpec(t)
	cause := errors.New("connection refused")
	_, err := callsFor(t, spec, unreachable{cause}).Start(context.Background(), spec.Calls[0].call())

	refused := outboundCallError(t, err)
	equal(t, 0, refused.Status)
	if !strings.Contains(refused.Error(), callsAuthority) {
		t.Fatalf("want a message naming %s, got %q", callsAuthority, refused.Error())
	}
	if !errors.Is(err, cause) {
		t.Fatalf("want the cause kept, got %#v", err)
	}
	var general *botrunner.Error
	if !errors.As(err, &general) {
		t.Fatalf("want the error to be a *botrunner.Error too, got %#v", err)
	}
}

func TestATokenProviderReplacesTheClientIDAndSecret(t *testing.T) {
	spec := outboundSpec(t)
	veloquix := newOutboundVeloquix(spec)
	calls, err := botrunner.NewOutboundCalls(botrunner.OutboundCallsOptions{
		AccountID:     spec.AccountID,
		ApplicationID: spec.ApplicationID,
		TokenProvider: func(context.Context) (string, error) { return "my-own-token", nil },
		Endpoint:      callsEndpoint,
		Authority:     callsAuthority,
		HTTPClient:    &http.Client{Transport: veloquix},
	})
	if err != nil {
		t.Fatal(err)
	}
	if _, err := calls.Start(context.Background(), spec.Calls[0].call()); err != nil {
		t.Fatal(err)
	}

	equal(t, 0, len(veloquix.tokenRequests))
	equal(t, "Bearer my-own-token", veloquix.calls[0].authorization)
}
