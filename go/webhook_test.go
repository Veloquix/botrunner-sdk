package botrunner_test

import (
	"bytes"
	"context"
	"crypto"
	"crypto/hmac"
	"crypto/rand"
	"crypto/rsa"
	"crypto/sha256"
	"encoding/base64"
	"encoding/json"
	"errors"
	"io"
	"log/slog"
	"math/big"
	"net/http"
	"net/http/httptest"
	"strings"
	"sync"
	"testing"
	"time"

	botrunner "code.veloquix.com/veloquix/botrunner-sdk/go"
)

const (
	issuer = "https://auth.veloquix.com/"
	keyID  = "test-key"
)

var (
	signingKey = newKey()
	otherKey   = newKey()

	greeter = botrunner.HandlerFunc(func(_ context.Context, c *botrunner.Conversation) error {
		c.Say("greeting", "Hello!")
		return nil
	})
)

func newKey() *rsa.PrivateKey {
	key, err := rsa.GenerateKey(rand.Reader, 2048)
	if err != nil {
		panic(err)
	}
	return key
}

// keyServer stands in for the issuer: it serves a key set and counts how often it is asked.
type keyServer struct {
	mu      sync.Mutex
	keys    map[string]*rsa.PrivateKey
	fetches int
	failing bool
}

func (s *keyServer) RoundTrip(request *http.Request) (*http.Response, error) {
	s.mu.Lock()
	defer s.mu.Unlock()

	s.fetches++
	if request.URL.String() != "https://auth.veloquix.com/.well-known/jwks" {
		return nil, errors.New("unexpected key URL " + request.URL.String())
	}
	if s.failing {
		return nil, errors.New("the issuer is unreachable")
	}

	type jwk struct {
		Type     string `json:"kty"`
		ID       string `json:"kid,omitempty"`
		Use      string `json:"use"`
		Modulus  string `json:"n"`
		Exponent string `json:"e"`
	}
	set := struct {
		Keys []jwk `json:"keys"`
	}{}
	for id, key := range s.keys {
		set.Keys = append(set.Keys, jwk{
			Type: "RSA", ID: id, Use: "sig",
			Modulus:  base64.RawURLEncoding.EncodeToString(key.N.Bytes()),
			Exponent: base64.RawURLEncoding.EncodeToString(big.NewInt(int64(key.E)).Bytes()),
		})
	}
	body, _ := json.Marshal(set)
	return &http.Response{
		StatusCode: http.StatusOK, Status: "200 OK", Header: http.Header{"Content-Type": {"application/json"}},
		Body: io.NopCloser(bytes.NewReader(body)), Request: request,
	}, nil
}

func (s *keyServer) count() int {
	s.mu.Lock()
	defer s.mu.Unlock()
	return s.fetches
}

func (s *keyServer) set(change func()) {
	s.mu.Lock()
	defer s.mu.Unlock()
	change()
}

type webhook struct {
	*botrunner.Bot
	keys *keyServer
	logs *bytes.Buffer
}

func newWebhook(t *testing.T, configure func(*botrunner.Options)) *webhook {
	t.Helper()
	keys := &keyServer{keys: map[string]*rsa.PrivateKey{keyID: signingKey}}
	logs := &bytes.Buffer{}
	options := botrunner.Options{
		AccountID: "1001", ApplicationID: "App-1",
		HTTPClient: &http.Client{Transport: keys},
		Logger:     slog.New(slog.NewTextHandler(logs, nil)),
	}
	if configure != nil {
		configure(&options)
	}

	bot, err := botrunner.New(options)
	if err != nil {
		t.Fatal(err)
	}
	return &webhook{Bot: bot, keys: keys, logs: logs}
}

func (w *webhook) status(t *testing.T, authorization string) int {
	t.Helper()
	result, err := w.Process(context.Background(), authorization, bytes.NewReader(readFixture(t, "requests/call-received.json")), greeter)
	if err != nil {
		t.Fatal(err)
	}
	return result.Status
}

// jwt describes a bearer token to sign; the zero value is a valid one.
type jwt struct {
	header  map[string]any
	claims  map[string]any
	key     *rsa.PrivateKey
	sign    func(signed string) []byte
	padding bool
}

func (k jwt) with(claim string, value any) jwt {
	claims := map[string]any{claim: value}
	for name, existing := range k.claims {
		if name != claim {
			claims[name] = existing
		}
	}
	k.claims = claims
	return k
}

func (k jwt) bearer() string {
	header := map[string]any{"alg": "RS256", "typ": "JWT", "kid": keyID}
	for name, value := range k.header {
		header[name] = value
	}
	now := time.Now()
	claims := map[string]any{
		"iss": issuer, "AccountId": "1001", "ApplicationId": "app-1",
		"nbf": now.Add(-5 * time.Minute).Unix(), "exp": now.Add(5 * time.Minute).Unix(),
	}
	for name, value := range k.claims {
		claims[name] = value
	}
	for _, values := range []map[string]any{header, claims} {
		for name, value := range values {
			if value == nil {
				delete(values, name)
			}
		}
	}

	encoding := base64.RawURLEncoding
	if k.padding {
		encoding = base64.URLEncoding
	}
	encode := func(value any) string {
		data, _ := json.Marshal(value)
		return encoding.EncodeToString(data)
	}
	signed := encode(header) + "." + encode(claims)

	var signature []byte
	if k.sign != nil {
		signature = k.sign(signed)
	} else {
		key := k.key
		if key == nil {
			key = signingKey
		}
		digest := sha256.Sum256([]byte(signed))
		signature, _ = rsa.SignPKCS1v15(rand.Reader, key, crypto.SHA256, digest[:])
	}
	return "Bearer " + signed + "." + encoding.EncodeToString(signature)
}

func TestValidCallRunsTheBotAndReplies(t *testing.T) {
	bot := newWebhook(t, nil)
	result, err := bot.Process(context.Background(), jwt{}.bearer(), bytes.NewReader(readFixture(t, "requests/call-received.json")), greeter)
	if err != nil {
		t.Fatal(err)
	}

	equal(t, 200, result.Status)
	reply := parseJSON(t, result.Body).(map[string]any)
	first := reply["actions"].([]any)[0].(map[string]any)
	equal(t, any("Talk"), first["type"])
	equal(t, any("Hello!"), first["message"])
	equal(t, any("00000000-0000-0000-0000-000000000001"), reply["conversationId"])
	equal(t, "", bot.logs.String())
}

func TestHandlerSeesWhoTheCallIsFor(t *testing.T) {
	var seen *botrunner.Conversation
	handler := botrunner.HandlerFunc(func(_ context.Context, c *botrunner.Conversation) error {
		seen = c
		return nil
	})

	_, err := newWebhook(t, nil).Process(context.Background(), jwt{}.bearer(), bytes.NewReader(readFixture(t, "requests/call-received.json")), handler)
	if err != nil {
		t.Fatal(err)
	}
	equal(t, "1001", seen.AccountID)
	equal(t, "app-1", seen.ApplicationID)
}

func TestKeysAreFetchedOnceAndReused(t *testing.T) {
	bot := newWebhook(t, nil)

	equal(t, 200, bot.status(t, jwt{}.bearer()))
	equal(t, 200, bot.status(t, jwt{}.bearer()))
	equal(t, 1, bot.keys.count())
}

func TestMissingOrMalformedTokenIsRefused(t *testing.T) {
	bot := newWebhook(t, nil)
	valid := strings.TrimPrefix(jwt{}.bearer(), "Bearer ")

	for _, header := range []string{
		"", "Basic abc", "Bearer not-a-token", "Bearer", "Bearer a b", valid, "Token " + valid,
		"Bearer " + valid + ".extra", "Bearer " + valid[:strings.LastIndex(valid, ".")],
		"Bearer " + valid[:strings.LastIndex(valid, ".")+1], "Bearer ..", "Bearer " + valid + "=",
	} {
		if status := bot.status(t, header); status != 401 {
			t.Fatalf("%q: status %d", header, status)
		}
	}

	if !strings.Contains(bot.logs.String(), "level=WARN") {
		t.Fatal("the refusals were not logged as warnings")
	}
	if strings.Contains(bot.logs.String(), valid) || strings.Contains(bot.logs.String(), "not-a-token") {
		t.Fatal("a token was logged")
	}
	equal(t, 200, bot.status(t, "bearer   "+valid))
}

func TestWrongAccountOrApplicationIsRefused(t *testing.T) {
	bot := newWebhook(t, nil)

	equal(t, 401, bot.status(t, jwt{}.with("AccountId", "2002").bearer()))
	equal(t, 401, bot.status(t, jwt{}.with("ApplicationId", "app-2").bearer()))
	equal(t, 401, bot.status(t, jwt{}.with("AccountId", nil).bearer()))
	equal(t, 401, bot.status(t, jwt{}.with("ApplicationId", " ").bearer()))
	equal(t, 401, bot.status(t, jwt{}.with("AccountId", true).bearer()))
	equal(t, 401, bot.status(t, jwt{}.with("AccountId", []string{"1001"}).bearer()))
}

func TestIDClaimsMayBeNumbersAndIgnoreCase(t *testing.T) {
	bot := newWebhook(t, nil)

	equal(t, 200, bot.status(t, jwt{}.with("AccountId", 1001).bearer()))
	equal(t, 200, bot.status(t, jwt{}.with("ApplicationId", "APP-1").bearer()))
}

func TestWrongIssuerExpiredOrForgedIsRefused(t *testing.T) {
	bot := newWebhook(t, nil)
	now := time.Now()

	equal(t, 401, bot.status(t, jwt{}.with("iss", "https://auth.example.test/").bearer()))
	equal(t, 401, bot.status(t, jwt{}.with("iss", nil).bearer()))
	equal(t, 401, bot.status(t, jwt{}.with("iss", []string{issuer}).bearer()))
	equal(t, 401, bot.status(t, jwt{}.with("exp", now.Add(-time.Hour).Unix()).with("nbf", now.Add(-2*time.Hour).Unix()).bearer()))
	equal(t, 401, bot.status(t, jwt{}.with("exp", nil).bearer()))
	equal(t, 401, bot.status(t, jwt{}.with("exp", "tomorrow").bearer()))
	equal(t, 401, bot.status(t, jwt{}.with("nbf", now.Add(time.Hour).Unix()).with("exp", now.Add(2*time.Hour).Unix()).bearer()))
	equal(t, 401, bot.status(t, jwt{}.with("nbf", "soon").bearer()))
	equal(t, 401, bot.status(t, jwt{key: otherKey}.bearer()))
	equal(t, 401, bot.status(t, jwt{padding: true}.bearer()))

	// Forged keys never cause another fetch: the key id was known.
	equal(t, 1, bot.keys.count())
}

func TestClockSkewIsAllowedForFiveMinutes(t *testing.T) {
	bot := newWebhook(t, nil)
	now := time.Now()

	equal(t, 200, bot.status(t, jwt{}.with("exp", now.Add(-4*time.Minute).Unix()).bearer()))
	equal(t, 401, bot.status(t, jwt{}.with("exp", now.Add(-6*time.Minute).Unix()).bearer()))
	equal(t, 200, bot.status(t, jwt{}.with("nbf", now.Add(4*time.Minute).Unix()).bearer()))
	equal(t, 401, bot.status(t, jwt{}.with("nbf", now.Add(6*time.Minute).Unix()).bearer()))
	equal(t, 200, bot.status(t, jwt{}.with("nbf", nil).bearer()))
	equal(t, 200, bot.status(t, jwt{}.with("exp", float64(now.Add(time.Minute).Unix())+0.5).bearer()))
}

func TestOnlyRS256IsAccepted(t *testing.T) {
	bot := newWebhook(t, nil)

	unsigned := jwt{header: map[string]any{"alg": "none"}, sign: func(string) []byte { return nil }}
	equal(t, 401, bot.status(t, unsigned.bearer()))
	equal(t, 401, bot.status(t, strings.TrimSuffix(unsigned.bearer(), ".")+"."))

	// A shared-secret signature keyed with the public key must not pass for an RSA one.
	shared := jwt{header: map[string]any{"alg": "HS256"}, sign: func(signed string) []byte {
		mac := hmac.New(sha256.New, signingKey.N.Bytes())
		mac.Write([]byte(signed))
		return mac.Sum(nil)
	}}
	equal(t, 401, bot.status(t, shared.bearer()))

	for _, algorithm := range []any{"rs256", "RS384", "PS256", "", nil, 256} {
		equal(t, 401, bot.status(t, jwt{header: map[string]any{"alg": algorithm}}.bearer()))
	}
	equal(t, 200, bot.status(t, jwt{}.bearer()))
}

func TestBothNamesOfTheDefaultIssuerAreAccepted(t *testing.T) {
	bot := newWebhook(t, nil)

	equal(t, 200, bot.status(t, jwt{}.with("iss", "https://auth.live.veloquix.com").bearer()))
	equal(t, 200, bot.status(t, jwt{}.with("iss", "https://auth.veloquix.com").bearer()))
	equal(t, 200, bot.status(t, jwt{}.with("iss", "https://auth.live.veloquix.com/").bearer()))
}

func TestAnotherAuthorityOnlyTrustsItself(t *testing.T) {
	keys := &keyServer{keys: map[string]*rsa.PrivateKey{keyID: signingKey}}
	var asked string
	transport := roundTripper(func(request *http.Request) (*http.Response, error) {
		asked = request.URL.String()
		request.URL.Host, request.URL.Path = "auth.veloquix.com", "/.well-known/jwks"
		return keys.RoundTrip(request)
	})
	bot := newWebhook(t, func(options *botrunner.Options) {
		options.Authority = "https://id.example.test/tenant"
		options.HTTPClient = &http.Client{Transport: transport}
	})

	equal(t, 200, bot.status(t, jwt{}.with("iss", "https://id.example.test/tenant").bearer()))
	equal(t, 200, bot.status(t, jwt{}.with("iss", "https://id.example.test/tenant/").bearer()))
	equal(t, 401, bot.status(t, jwt{}.bearer()))
	equal(t, "https://id.example.test/tenant/.well-known/jwks", asked)
}

type roundTripper func(*http.Request) (*http.Response, error)

func (f roundTripper) RoundTrip(request *http.Request) (*http.Response, error) { return f(request) }

func TestAuthorizeReplacesTheFixedIDs(t *testing.T) {
	bot := newWebhook(t, func(options *botrunner.Options) {
		options.AccountID, options.ApplicationID = "", ""
		options.Authorize = func(accountID, applicationID string) bool {
			return accountID == "2002" && applicationID == "app-9"
		}
	})

	equal(t, 200, bot.status(t, jwt{}.with("AccountId", "2002").with("ApplicationId", "app-9").bearer()))
	equal(t, 401, bot.status(t, jwt{}.bearer()))
}

func TestUnknownKeyRefetchesAtMostEveryThirtySeconds(t *testing.T) {
	bot := newWebhook(t, nil)
	now := time.Now()
	bot.SetClock(func() time.Time { return now })
	rotated := jwt{header: map[string]any{"kid": "next-key"}, key: otherKey}

	equal(t, 200, bot.status(t, jwt{}.bearer()))
	equal(t, 1, bot.keys.count())

	// Too soon after the last fetch to ask again.
	equal(t, 401, bot.status(t, rotated.bearer()))
	equal(t, 1, bot.keys.count())

	// Later the keys are fetched again, once, and still do not hold the key.
	now = now.Add(31 * time.Second)
	equal(t, 401, bot.status(t, rotated.bearer()))
	equal(t, 2, bot.keys.count())

	// Once the issuer publishes the new key it is picked up on the next allowed fetch.
	bot.keys.set(func() { bot.keys.keys["next-key"] = otherKey })
	equal(t, 401, bot.status(t, rotated.bearer()))
	now = now.Add(31 * time.Second)
	equal(t, 200, bot.status(t, rotated.bearer()))
	equal(t, 3, bot.keys.count())
	equal(t, 200, bot.status(t, jwt{}.bearer()))
	equal(t, 3, bot.keys.count())
}

func TestTokenWithoutKeyIDNeedsExactlyOneKey(t *testing.T) {
	anonymous := jwt{header: map[string]any{"kid": nil}}

	bot := newWebhook(t, nil)
	equal(t, 200, bot.status(t, anonymous.bearer()))

	bot = newWebhook(t, nil)
	bot.keys.set(func() { bot.keys.keys["second"] = otherKey })
	equal(t, 401, bot.status(t, anonymous.bearer()))
}

func TestUnreachableIssuerRefusesAndRecovers(t *testing.T) {
	bot := newWebhook(t, nil)
	bot.keys.set(func() { bot.keys.failing = true })

	equal(t, 401, bot.status(t, jwt{}.bearer()))
	bot.keys.set(func() { bot.keys.failing = false })
	equal(t, 200, bot.status(t, jwt{}.bearer()))
}

func TestWeakOrUnusableKeysAreIgnored(t *testing.T) {
	weak, err := rsa.GenerateKey(rand.Reader, 1024)
	if err != nil {
		t.Skip(err)
	}
	bot := newWebhook(t, nil)
	bot.keys.set(func() { bot.keys.keys = map[string]*rsa.PrivateKey{keyID: weak} })

	equal(t, 401, bot.status(t, jwt{key: weak}.bearer()))
}

func TestUnreadableBodyIsABadRequest(t *testing.T) {
	bot := newWebhook(t, nil)
	for _, body := range []string{"{ nope", "null", ""} {
		result, err := bot.Process(context.Background(), jwt{}.bearer(), strings.NewReader(body), greeter)
		if err != nil {
			t.Fatal(err)
		}
		equal(t, 400, result.Status)
		equal(t, 0, len(result.Body))
	}
}

func TestHandlerErrorsPropagate(t *testing.T) {
	bot := newWebhook(t, nil)
	failure := errors.New("the database is down")
	failing := botrunner.HandlerFunc(func(context.Context, *botrunner.Conversation) error { return failure })
	body := func() io.Reader { return bytes.NewReader(readFixture(t, "requests/call-received.json")) }

	if _, err := bot.Process(context.Background(), jwt{}.bearer(), body(), failing); !errors.Is(err, failure) {
		t.Fatalf("handler error: %v", err)
	}

	incomplete := botrunner.HandlerFunc(func(_ context.Context, c *botrunner.Conversation) error {
		c.Add(&botrunner.LLMChat{Name: "chat"})
		return nil
	})
	if _, err := bot.Process(context.Background(), jwt{}.bearer(), body(), incomplete); !isSDKError(err) {
		t.Fatalf("incomplete action: %v", err)
	}

	cancelled, cancel := context.WithCancel(context.Background())
	cancel()
	fresh := newWebhook(t, func(options *botrunner.Options) { options.HTTPClient = nil })
	if _, err := fresh.Process(cancelled, jwt{}.bearer(), body(), greeter); !errors.Is(err, context.Canceled) {
		t.Fatalf("cancelled: %v", err)
	}
}

func TestHTTPHandler(t *testing.T) {
	bot := newWebhook(t, nil)
	post := func(handler botrunner.Handler, method, authorization string) *httptest.ResponseRecorder {
		request := httptest.NewRequest(method, "/botrunner", bytes.NewReader(readFixture(t, "requests/call-received.json")))
		if authorization != "" {
			request.Header.Set("Authorization", authorization)
		}
		recorder := httptest.NewRecorder()
		bot.Handler(handler).ServeHTTP(recorder, request)
		return recorder
	}

	ok := post(greeter, http.MethodPost, jwt{}.bearer())
	equal(t, 200, ok.Code)
	equal(t, "application/json", ok.Header().Get("Content-Type"))
	equal(t, any("00000000-0000-0000-0000-000000000001"), parseJSON(t, ok.Body.Bytes()).(map[string]any)["conversationId"])

	refused := post(greeter, http.MethodPost, "")
	equal(t, 401, refused.Code)
	equal(t, 0, refused.Body.Len())

	equal(t, 405, post(greeter, http.MethodGet, jwt{}.bearer()).Code)

	failing := botrunner.HandlerFunc(func(context.Context, *botrunner.Conversation) error { return errors.New("boom") })
	failed := post(failing, http.MethodPost, jwt{}.bearer())
	equal(t, 500, failed.Code)
	equal(t, 0, failed.Body.Len())
	if !strings.Contains(bot.logs.String(), "boom") {
		t.Fatal("the handler error was not logged")
	}
}

func TestMissingConfigurationFailsAtStartup(t *testing.T) {
	for _, options := range []botrunner.Options{
		{},
		{AccountID: "1"},
		{ApplicationID: "2"},
		{AccountID: "1", ApplicationID: "2", Authority: "http://plain.example.test"},
		{AccountID: "1", ApplicationID: "2", Authority: "not a url"},
	} {
		if _, err := botrunner.New(options); !isSDKError(err) {
			t.Fatalf("%+v: %v", options, err)
		}
	}

	if _, err := botrunner.New(botrunner.Options{Authorize: func(string, string) bool { return true }}); err != nil {
		t.Fatal(err)
	}
}

func TestConcurrentCallsShareOneKeyFetch(t *testing.T) {
	bot := newWebhook(t, nil)
	body := readFixture(t, "requests/call-received.json")
	bearer := jwt{}.bearer()

	var group sync.WaitGroup
	statuses := make([]int, 16)
	for i := range statuses {
		group.Add(1)
		go func() {
			defer group.Done()
			result, err := bot.Process(context.Background(), bearer, bytes.NewReader(body), greeter)
			if err == nil {
				statuses[i] = result.Status
			}
		}()
	}
	group.Wait()

	for _, status := range statuses {
		equal(t, 200, status)
	}
	equal(t, 1, bot.keys.count())
}

func TestSecretsAndFilesAreFetchedFromBotRunner(t *testing.T) {
	var sealed struct {
		Secrets []struct {
			Name   string `json:"name"`
			Sealed string `json:"sealed"`
			Value  string `json:"value"`
		} `json:"secrets"`
	}
	if err := json.Unmarshal(readFixture(t, "secrets.json"), &sealed); err != nil {
		t.Fatal(err)
	}

	const base = "/v1/conversations/00000000-0000-0000-0000-000000000001"
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if r.Header.Get("Authorization") != "Bearer app-token" {
			w.WriteHeader(http.StatusUnauthorized)
			_, _ = w.Write([]byte("who are you?"))
			return
		}

		switch {
		case r.Method == http.MethodPost && r.URL.Path == base+"/secrets":
			var asked struct {
				Names []string `json:"names"`
			}
			if err := json.NewDecoder(r.Body).Decode(&asked); err != nil {
				w.WriteHeader(http.StatusBadRequest)
				return
			}
			secrets := map[string]string{}
			for _, name := range asked.Names {
				for _, secret := range sealed.Secrets {
					if secret.Name == name {
						secrets[name] = secret.Sealed
					}
				}
			}
			w.Header().Set("Content-Type", "application/json")
			_ = json.NewEncoder(w).Encode(map[string]any{"secrets": secrets})
		case r.Method == http.MethodGet && r.URL.EscapedPath() == base+"/files/prompts/my%20file%2B1.json":
			w.Header().Set("Content-Type", "application/json")
			_, _ = w.Write([]byte(`{"topic":"help"}`))
		default:
			w.WriteHeader(http.StatusNotFound)
		}
	}))
	defer server.Close()

	var request map[string]any
	if err := json.Unmarshal(readFixture(t, "requests/chat-answer.json"), &request); err != nil {
		t.Fatal(err)
	}
	request["botRunnerUrl"] = server.URL + "/"
	body, _ := json.Marshal(request)
	c, err := botrunner.ParseConversation(body, &botrunner.ParseOptions{HTTPClient: server.Client()})
	if err != nil {
		t.Fatal(err)
	}
	ctx := context.Background()

	value, err := c.Secret(ctx, "app-token", "crm-key")
	if err != nil {
		t.Fatal(err)
	}
	equal(t, "s3cr3t-value", value)

	values, err := c.Secrets(ctx, "app-token", "crm-key", "greeting", "crm-key", "empty")
	if err != nil {
		t.Fatal(err)
	}
	equal(t, map[string]string{"crm-key": "s3cr3t-value", "greeting": "héllo wörld ✓", "empty": ""}, values)

	if _, err := c.Secret(ctx, "app-token", "nope"); !isSDKError(err) {
		t.Fatalf("unknown secret: %v", err)
	}
	if _, err := c.Secret(ctx, "wrong-token", "crm-key"); !isSDKError(err) || !strings.Contains(err.Error(), "401") || !strings.Contains(err.Error(), "who are you?") {
		t.Fatalf("wrong token: %v", err)
	}

	file, err := c.File(ctx, "app-token", "/prompts/my file+1.json")
	if err != nil {
		t.Fatal(err)
	}
	equal(t, "/prompts/my file+1.json", file.Path)
	equal(t, "application/json", file.ContentType)
	equal(t, `{"topic":"help"}`, file.Text())

	if _, err := c.File(ctx, "app-token", "missing.txt"); !isSDKError(err) || !strings.Contains(err.Error(), "missing.txt") {
		t.Fatalf("missing file: %v", err)
	}

	delete(request, "botRunnerUrl")
	body, _ = json.Marshal(request)
	offline, err := botrunner.ParseConversation(body, nil)
	if err != nil {
		t.Fatal(err)
	}
	if _, err := offline.Secret(ctx, "app-token", "crm-key"); !isSDKError(err) {
		t.Fatalf("no BotRunner URL: %v", err)
	}
}
