package botrunner

import (
	"context"
	"io"
	"log/slog"
	"net/http"
	"net/url"
	"strings"
)

const defaultAuthority = "https://auth.veloquix.com/"

// Options say how the SDK recognizes calls from BotRunner that are meant for your bot.
type Options struct {
	// AccountID is your Veloquix account id. Calls for any other account are refused.
	AccountID string

	// ApplicationID is your bot's application id. Calls for any other application are refused.
	ApplicationID string

	// Authorize decides which calls to accept when one endpoint serves several bots: it
	// receives the call's account id and application id and returns true to accept it. It
	// replaces the two fixed ids above.
	Authorize func(accountID, applicationID string) bool

	// Authority is who issues BotRunner's credentials. Leave this alone unless Veloquix tells
	// you otherwise.
	Authority string

	// Messages is the bot's wording by key and language; see [Conversation.Text].
	Messages *MessageCatalog

	// Logger receives a warning for every refused call; nil means [slog.Default].
	Logger *slog.Logger

	// HTTPClient is used to fetch the keys that verify BotRunner's calls, and secrets and
	// files; nil means [http.DefaultClient].
	HTTPClient *http.Client
}

// Result is what to send back to BotRunner: an HTTP status and, on success, a JSON body to send
// as application/json.
type Result struct {
	Status int
	Body   []byte
}

// Bot receives webhook calls from BotRunner: it checks the caller, runs your handler, and
// produces the reply. Create one with [New] and share it; it is safe for concurrent use.
type Bot struct {
	tokens   *tokenValidator
	messages *MessageCatalog
	logger   *slog.Logger
	client   *http.Client
}

// New returns a bot for the given options. It returns an error when neither the account and
// application ids nor Authorize are set, or when Authority is not an https URL.
func New(options Options) (*Bot, error) {
	if options.Authorize == nil && (strings.TrimSpace(options.AccountID) == "" || strings.TrimSpace(options.ApplicationID) == "") {
		return nil, errorf("Set AccountID and ApplicationID (or Authorize) before starting the bot.")
	}

	authority := orDefault(options.Authority, defaultAuthority)
	if parsed, err := url.Parse(authority); err != nil || parsed.Scheme != "https" || parsed.Host == "" {
		return nil, errorf("Authority must be an https URL.")
	}

	logger := options.Logger
	if logger == nil {
		logger = slog.Default()
	}
	client := options.HTTPClient
	if client == nil {
		client = http.DefaultClient
	}

	return &Bot{
		tokens:   newTokenValidator(options, authority, logger, client),
		messages: options.Messages,
		logger:   logger,
		client:   client,
	}, nil
}

// Handler returns an [http.Handler] that receives BotRunner's calls and runs handler for each;
// give the URL you serve it on to Veloquix as your bot's webhook. An error from handler is
// logged and answered with 500, and nothing is sent to BotRunner.
func (b *Bot) Handler(handler Handler) http.Handler {
	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if r.Method != http.MethodPost {
			w.Header().Set("Allow", http.MethodPost)
			w.WriteHeader(http.StatusMethodNotAllowed)
			return
		}

		result, err := b.Process(r.Context(), r.Header.Get("Authorization"), r.Body, handler)
		if err != nil {
			b.logger.ErrorContext(r.Context(), "BotRunner webhook failed.", "error", err)
			w.WriteHeader(http.StatusInternalServerError)
			return
		}

		if result.Body != nil {
			w.Header().Set("Content-Type", "application/json")
		}
		w.WriteHeader(result.Status)
		_, _ = w.Write(result.Body)
	})
}

// Process handles one call without depending on net/http, for a serverless function or anything
// else that can receive an HTTP POST. Pass the request's Authorization header and its body. The
// result is 401 when the caller is not BotRunner or the call is for another bot, 400 when the
// body is unreadable, and 200 with the reply otherwise. An error from handler, or from building
// its reply, is returned as is.
func (b *Bot) Process(ctx context.Context, authorization string, body io.Reader, handler Handler) (Result, error) {
	caller, err := b.tokens.validate(ctx, authorization)
	if err != nil {
		return Result{}, err
	}
	if caller == nil {
		return Result{Status: http.StatusUnauthorized}, nil
	}

	content, err := io.ReadAll(body)
	if err != nil {
		if ctx.Err() != nil {
			return Result{}, ctx.Err()
		}
		b.logger.WarnContext(ctx, "BotRunner webhook refused: the request body could not be read.", "error", err)
		return Result{Status: http.StatusBadRequest}, nil
	}
	conversation, err := ParseConversation(content, &ParseOptions{
		AccountID:     caller.accountID,
		ApplicationID: caller.applicationID,
		Messages:      b.messages,
		HTTPClient:    b.client,
	})
	if err != nil {
		b.logger.WarnContext(ctx, "BotRunner webhook refused: the request body could not be read.", "error", err)
		return Result{Status: http.StatusBadRequest}, nil
	}

	if err := handler.Handle(ctx, conversation); err != nil {
		return Result{}, err
	}
	reply, err := conversation.ResponseJSON()
	if err != nil {
		return Result{}, err
	}
	return Result{Status: http.StatusOK, Body: reply}, nil
}
