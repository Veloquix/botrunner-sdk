package botrunner

import (
	"bytes"
	"context"
	"crypto/aes"
	"crypto/cipher"
	"encoding/base64"
	"encoding/json"
	"fmt"
	"io"
	"net/http"
	"slices"
	"strings"
	"time"
)

const (
	secretKeySize   = 32
	secretNonceSize = 12
	secretTagSize   = 16

	resourceTimeout = 30 * time.Second
	maxErrorDetail  = 4 << 10
)

// Secret returns the value of one of the application's secrets. Pass your bot's own application
// token.
func (c *Conversation) Secret(ctx context.Context, applicationToken, name string) (string, error) {
	secrets, err := c.Secrets(ctx, applicationToken, name)
	if err != nil {
		return "", err
	}
	value, ok := secrets[name]
	if !ok {
		return "", errorf("BotRunner did not return the secret '%s'.", name)
	}
	return value, nil
}

// Secrets returns the values of several of the application's secrets, by name. Every name must
// be one of the conversation's SecretNames. Pass your bot's own application token.
func (c *Conversation) Secrets(ctx context.Context, applicationToken string, names ...string) (map[string]string, error) {
	var distinct []string
	for _, name := range names {
		if !slices.Contains(distinct, name) {
			distinct = append(distinct, name)
		}
	}
	body, err := json.Marshal(struct {
		Names []string `json:"names"`
	}{Names: list(distinct)})
	if err != nil {
		return nil, err
	}

	ctx, cancel := context.WithTimeout(ctx, resourceTimeout)
	defer cancel()

	response, err := c.resource(ctx, http.MethodPost, "secrets", applicationToken, body)
	if err != nil {
		return nil, err
	}
	defer response.Body.Close()
	if err := ensureSuccess(response, "secrets"); err != nil {
		return nil, err
	}

	var sealed struct {
		Secrets map[string]string `json:"secrets"`
	}
	if err := json.NewDecoder(response.Body).Decode(&sealed); err != nil {
		return nil, &Error{Message: "BotRunner's reply to the secrets request could not be read.", Err: err}
	}

	secrets := make(map[string]string, len(sealed.Secrets))
	for name, value := range sealed.Secrets {
		opened, err := openSecret(c.secretKey, name, value)
		if err != nil {
			return nil, err
		}
		secrets[name] = opened
	}
	return secrets, nil
}

// File returns one of the files attached to the application. The path must be one of the
// conversation's Files. Pass your bot's own application token.
func (c *Conversation) File(ctx context.Context, applicationToken, path string) (*File, error) {
	segments := strings.Split(strings.Trim(path, "/"), "/")
	for i, segment := range segments {
		segments[i] = escapeSegment(segment)
	}

	ctx, cancel := context.WithTimeout(ctx, resourceTimeout)
	defer cancel()

	response, err := c.resource(ctx, http.MethodGet, "files/"+strings.Join(segments, "/"), applicationToken, nil)
	if err != nil {
		return nil, err
	}
	defer response.Body.Close()
	if err := ensureSuccess(response, fmt.Sprintf("file '%s'", path)); err != nil {
		return nil, err
	}

	content, err := io.ReadAll(response.Body)
	if err != nil {
		return nil, &Error{Message: fmt.Sprintf("The file '%s' could not be read.", path), Err: err}
	}
	return &File{Path: path, ContentType: response.Header.Get("Content-Type"), Content: content}, nil
}

// resource calls one of the conversation's own resources on BotRunner.
func (c *Conversation) resource(ctx context.Context, method, relative, applicationToken string, body []byte) (*http.Response, error) {
	if strings.TrimSpace(c.botRunnerURL) == "" {
		return nil, errorf("Secrets and files are not available for this conversation.")
	}

	url := strings.TrimRight(c.botRunnerURL, "/") + "/v1/conversations/" + escapeSegment(c.ID) + "/" + relative
	var reader io.Reader
	if body != nil {
		reader = bytes.NewReader(body)
	}
	request, err := http.NewRequestWithContext(ctx, method, url, reader)
	if err != nil {
		return nil, &Error{Message: "The request to BotRunner could not be built.", Err: err}
	}
	request.Header.Set("Authorization", "Bearer "+applicationToken)
	if body != nil {
		request.Header.Set("Content-Type", "application/json; charset=utf-8")
	}

	client := c.client
	if client == nil {
		client = http.DefaultClient
	}
	response, err := client.Do(request)
	if err != nil {
		return nil, &Error{Message: "BotRunner could not be reached.", Err: err}
	}
	return response, nil
}

func ensureSuccess(response *http.Response, what string) error {
	if response.StatusCode >= 200 && response.StatusCode <= 299 {
		return nil
	}
	detail, _ := io.ReadAll(io.LimitReader(response.Body, maxErrorDetail))
	message := fmt.Sprintf("BotRunner refused %s: %s. %s", what, response.Status, detail)
	return errorf("%s", strings.TrimRight(message, " \r\n\t"))
}

// escapeSegment percent-encodes everything in a path segment except unreserved characters.
func escapeSegment(segment string) string {
	const hex = "0123456789ABCDEF"
	var escaped strings.Builder
	for i := 0; i < len(segment); i++ {
		b := segment[i]
		switch {
		case b >= 'A' && b <= 'Z', b >= 'a' && b <= 'z', b >= '0' && b <= '9',
			b == '-', b == '_', b == '.', b == '~':
			escaped.WriteByte(b)
		default:
			escaped.WriteByte('%')
			escaped.WriteByte(hex[b>>4])
			escaped.WriteByte(hex[b&0x0F])
		}
	}
	return escaped.String()
}

// openSecret opens a secret value BotRunner sealed for one conversation: AES-256-GCM, laid out
// as base64 of nonce (12 bytes) + ciphertext + tag (16 bytes), bound to the secret's name.
func openSecret(key, name, sealedValue string) (string, error) {
	unreadable := fmt.Sprintf("The secret '%s' could not be read.", name)

	keyBytes, err := base64.StdEncoding.DecodeString(key)
	if err != nil {
		return "", &Error{Message: unreadable, Err: err}
	}
	sealed, err := base64.StdEncoding.DecodeString(sealedValue)
	if err != nil {
		return "", &Error{Message: unreadable, Err: err}
	}
	if len(keyBytes) != secretKeySize || len(sealed) < secretNonceSize+secretTagSize {
		return "", &Error{Message: unreadable}
	}

	block, err := aes.NewCipher(keyBytes)
	if err != nil {
		return "", &Error{Message: unreadable, Err: err}
	}
	gcm, err := cipher.NewGCM(block)
	if err != nil {
		return "", &Error{Message: unreadable, Err: err}
	}
	plain, err := gcm.Open(nil, sealed[:secretNonceSize], sealed[secretNonceSize:], []byte(name))
	if err != nil {
		return "", &Error{Message: unreadable, Err: err}
	}
	return string(plain), nil
}
