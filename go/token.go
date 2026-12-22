package botrunner

import (
	"context"
	"crypto"
	"crypto/rsa"
	"crypto/sha256"
	"crypto/x509"
	"encoding/base64"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"log/slog"
	"math"
	"math/big"
	"net/http"
	"slices"
	"strconv"
	"strings"
	"sync"
	"time"
)

const (
	alternateAuthority = "https://auth.live.veloquix.com/"
	accountIDClaim     = "AccountId"
	applicationIDClaim = "ApplicationId"

	clockSkew             = 5 * time.Minute
	minKeyRefreshInterval = 30 * time.Second
	keyFetchTimeout       = 10 * time.Second
	maxKeySetSize         = 1 << 20
	minKeyBits            = 2048
)

var errKeyNotFound = errors.New("the token's signing key is not known")

// caller is who a verified webhook call is for.
type caller struct {
	accountID     string
	applicationID string
}

type signingKey struct {
	id  string
	key *rsa.PublicKey
}

// tokenValidator checks that a webhook call really comes from BotRunner and is meant for this
// bot: a signed, unexpired bearer token from the expected issuer whose account and application
// ids are accepted.
type tokenValidator struct {
	accountID     string
	applicationID string
	authorize     func(accountID, applicationID string) bool
	logger        *slog.Logger
	client        *http.Client
	keysURL       string
	issuers       []string
	authority     *x509.Certificate // vouches for the certificates tokens carry; nil for another issuer
	now           func() time.Time

	fetching    sync.Mutex // held while the keys are being fetched
	mu          sync.Mutex // guards the fields below
	keys        []signingKey
	keysLoaded  bool
	keysFetched time.Time
}

func newTokenValidator(options Options, authority string, logger *slog.Logger, client *http.Client) *tokenValidator {
	authority = strings.TrimRight(authority, "/") + "/"

	// The default issuer is known by two names; any other authority only trusts itself.
	names := []string{authority}
	var certificateAuthority *x509.Certificate
	if authority == defaultAuthority || authority == alternateAuthority {
		names = []string{defaultAuthority, alternateAuthority}
		certificateAuthority = parseAuthority(veloquixAuthority)
	}
	var issuers []string
	for _, name := range names {
		issuers = append(issuers, name, strings.TrimRight(name, "/"))
	}

	return &tokenValidator{
		accountID:     options.AccountID,
		applicationID: options.ApplicationID,
		authorize:     options.Authorize,
		logger:        logger,
		client:        client,
		keysURL:       authority + ".well-known/jwks",
		issuers:       issuers,
		authority:     certificateAuthority,
		now:           time.Now,
	}
}

// validate returns who the call is for, or nil when it must be refused. The error is only set
// when ctx ended before the token could be checked.
func (v *tokenValidator) validate(ctx context.Context, authorization string) (*caller, error) {
	token := readBearer(authorization)
	if token == "" {
		v.logger.WarnContext(ctx, "BotRunner webhook refused: no bearer token on the request.")
		return nil, nil
	}

	claims, err := v.verify(ctx, token)
	if err != nil {
		if ctx.Err() != nil {
			return nil, ctx.Err()
		}
		v.logger.WarnContext(ctx, "BotRunner webhook refused: the token is not valid.", "reason", err.Error())
		return nil, nil
	}

	accountID, applicationID := claimText(claims[accountIDClaim]), claimText(claims[applicationIDClaim])
	if accountID == "" || applicationID == "" || !v.accepts(accountID, applicationID) {
		v.logger.WarnContext(ctx, "BotRunner webhook refused: the call is for an account and application this bot does not serve.",
			"accountId", accountID, "applicationId", applicationID)
		return nil, nil
	}
	return &caller{accountID: accountID, applicationID: applicationID}, nil
}

func (v *tokenValidator) accepts(accountID, applicationID string) bool {
	if v.authorize != nil {
		return v.authorize(accountID, applicationID)
	}
	return strings.EqualFold(v.accountID, accountID) && strings.EqualFold(v.applicationID, applicationID)
}

// verify checks the token's signature, issuer and lifetime and returns its claims.
func (v *tokenValidator) verify(ctx context.Context, token string) (map[string]json.RawMessage, error) {
	segments := strings.Split(token, ".")
	if len(segments) != 3 {
		return nil, errors.New("the token is not a signed JWT")
	}

	var header map[string]json.RawMessage
	if err := decodeSegment(segments[0], &header); err != nil {
		return nil, fmt.Errorf("the token header is unreadable: %w", err)
	}
	// Only RS256 is accepted; in particular never "none" or a shared-secret algorithm.
	if algorithm, ok := jsonString(header["alg"]); !ok || algorithm != "RS256" {
		return nil, errors.New("the token is not signed with RS256")
	}
	keyID, _ := jsonString(header["kid"])

	signature, err := base64.RawURLEncoding.Strict().DecodeString(segments[2])
	if err != nil || len(signature) == 0 {
		return nil, errors.New("the token signature is unreadable")
	}

	var claims map[string]json.RawMessage
	if err := decodeSegment(segments[1], &claims); err != nil {
		return nil, fmt.Errorf("the token payload is unreadable: %w", err)
	}
	issuer, _ := jsonString(claims["iss"])

	now := v.now()
	var key *rsa.PublicKey
	if v.authority != nil {
		key = certificateKey(header["x5c"], issuer, v.authority, now)
	}
	if key == nil {
		// The published keys only speak for the authority they came from.
		if !slices.Contains(v.issuers, issuer) {
			return nil, errors.New("the token comes from an issuer that is not trusted")
		}
		key, err = v.findKey(ctx, keyID, false)
		if errors.Is(err, errKeyNotFound) {
			// The signing key may have been rotated since the keys were fetched.
			key, err = v.findKey(ctx, keyID, true)
		}
		if err != nil {
			return nil, err
		}
	}

	digest := sha256.Sum256([]byte(segments[0] + "." + segments[1]))
	if err := rsa.VerifyPKCS1v15(key, crypto.SHA256, digest[:], signature); err != nil {
		return nil, errors.New("the token signature does not match")
	}

	expires, ok := jsonTime(claims["exp"])
	if !ok {
		return nil, errors.New("the token has no expiry")
	}
	if now.After(expires.Add(clockSkew)) {
		return nil, errors.New("the token has expired")
	}
	if raw, present := claims["nbf"]; present && string(raw) != "null" {
		notBefore, ok := jsonTime(raw)
		if !ok {
			return nil, errors.New("the token's start time is unreadable")
		}
		if now.Add(clockSkew).Before(notBefore) {
			return nil, errors.New("the token is not valid yet")
		}
	}
	return claims, nil
}

// findKey picks the key the token names. A token that names none is only matched when there is
// exactly one key to choose from.
func (v *tokenValidator) findKey(ctx context.Context, keyID string, refresh bool) (*rsa.PublicKey, error) {
	keys, err := v.getKeys(ctx, refresh)
	if err != nil {
		return nil, err
	}

	if keyID == "" {
		if len(keys) == 1 {
			return keys[0].key, nil
		}
		return nil, errKeyNotFound
	}
	for _, candidate := range keys {
		if candidate.id == keyID {
			return candidate.key, nil
		}
	}
	return nil, errKeyNotFound
}

// getKeys returns the cached keys, fetching them the first time and, when refresh is asked for,
// again if the last fetch is old enough.
func (v *tokenValidator) getKeys(ctx context.Context, refresh bool) ([]signingKey, error) {
	keys, fetched, ok := v.cachedKeys(refresh)
	if ok {
		return keys, nil
	}

	v.fetching.Lock()
	defer v.fetching.Unlock()

	// Another call may have fetched the keys while this one waited its turn.
	if keys, latest, loaded := v.cachedKeys(false); loaded && !latest.Equal(fetched) {
		return keys, nil
	}

	keys, err := v.fetchKeys(ctx)
	if err != nil {
		return nil, fmt.Errorf("the signing keys could not be fetched: %w", err)
	}

	v.mu.Lock()
	defer v.mu.Unlock()
	v.keys, v.keysLoaded, v.keysFetched = keys, true, v.now()
	return keys, nil
}

// cachedKeys returns the cached keys and when they were fetched. It reports false when there
// are none yet, or when a refresh is asked for and allowed.
func (v *tokenValidator) cachedKeys(refresh bool) ([]signingKey, time.Time, bool) {
	v.mu.Lock()
	defer v.mu.Unlock()

	usable := v.keysLoaded && !(refresh && v.now().Sub(v.keysFetched) > minKeyRefreshInterval)
	return v.keys, v.keysFetched, usable
}

func (v *tokenValidator) fetchKeys(ctx context.Context) ([]signingKey, error) {
	ctx, cancel := context.WithTimeout(ctx, keyFetchTimeout)
	defer cancel()

	request, err := http.NewRequestWithContext(ctx, http.MethodGet, v.keysURL, nil)
	if err != nil {
		return nil, err
	}
	request.Header.Set("Accept", "application/json")
	response, err := v.client.Do(request)
	if err != nil {
		return nil, err
	}
	defer response.Body.Close()
	if response.StatusCode < 200 || response.StatusCode > 299 {
		return nil, fmt.Errorf("unexpected status %s", response.Status)
	}

	body, err := io.ReadAll(io.LimitReader(response.Body, maxKeySetSize))
	if err != nil {
		return nil, err
	}
	return parseKeySet(body)
}

// parseKeySet reads the RSA signing keys out of a JSON Web Key Set, skipping anything else.
func parseKeySet(data []byte) ([]signingKey, error) {
	var set struct {
		Keys []struct {
			Type     string `json:"kty"`
			ID       string `json:"kid"`
			Use      string `json:"use"`
			Modulus  string `json:"n"`
			Exponent string `json:"e"`
		} `json:"keys"`
	}
	if err := json.Unmarshal(data, &set); err != nil {
		return nil, err
	}

	keys := []signingKey{}
	for _, entry := range set.Keys {
		if entry.Type != "RSA" || (entry.Use != "" && entry.Use != "sig") {
			continue
		}
		modulus, err := decodeKeyPart(entry.Modulus)
		if err != nil {
			continue
		}
		exponent, err := decodeKeyPart(entry.Exponent)
		if err != nil {
			continue
		}

		n, e := new(big.Int).SetBytes(modulus), new(big.Int).SetBytes(exponent)
		if n.BitLen() < minKeyBits || !e.IsInt64() || e.Int64() < 3 || e.Int64() > math.MaxInt32 || e.Bit(0) == 0 {
			continue
		}
		keys = append(keys, signingKey{id: entry.ID, key: &rsa.PublicKey{N: n, E: int(e.Int64())}})
	}
	return keys, nil
}

func decodeKeyPart(text string) ([]byte, error) {
	part, err := base64.RawURLEncoding.DecodeString(strings.TrimRight(text, "="))
	if err == nil && len(part) == 0 {
		err = errors.New("empty")
	}
	return part, err
}

func readBearer(authorization string) string {
	parts := strings.FieldsFunc(authorization, func(r rune) bool { return r == ' ' })
	if len(parts) == 2 && strings.EqualFold(parts[0], "Bearer") {
		return parts[1]
	}
	return ""
}

// decodeSegment reads one base64url segment of a token (no padding allowed) as a JSON object.
func decodeSegment(segment string, into *map[string]json.RawMessage) error {
	decoded, err := base64.RawURLEncoding.Strict().DecodeString(segment)
	if err != nil {
		return err
	}
	if err := json.Unmarshal(decoded, into); err != nil {
		return err
	}
	if *into == nil {
		return errors.New("not an object")
	}
	return nil
}

func jsonString(raw json.RawMessage) (string, bool) {
	if len(raw) == 0 || raw[0] != '"' {
		return "", false
	}
	var text string
	if err := json.Unmarshal(raw, &text); err != nil {
		return "", false
	}
	return text, true
}

// jsonTime reads a numeric date: seconds since the Unix epoch.
func jsonTime(raw json.RawMessage) (time.Time, bool) {
	if len(raw) == 0 || raw[0] == '"' {
		return time.Time{}, false
	}
	seconds, err := strconv.ParseFloat(string(raw), 64)
	if err != nil || math.IsNaN(seconds) || math.Abs(seconds) > 1e12 {
		return time.Time{}, false
	}
	return time.Unix(int64(seconds), 0), true
}

// claimText reads an id claim, which may be a string or a number, as text. Anything else, or a
// blank value, counts as missing.
func claimText(raw json.RawMessage) string {
	if text, ok := jsonString(raw); ok {
		if strings.TrimSpace(text) == "" {
			return ""
		}
		return text
	}
	var number json.Number
	if len(raw) > 0 && (raw[0] == '-' || (raw[0] >= '0' && raw[0] <= '9')) && json.Unmarshal(raw, &number) == nil {
		return number.String()
	}
	return ""
}
