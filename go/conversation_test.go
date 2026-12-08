package botrunner_test

import (
	"context"
	"errors"
	"strings"
	"testing"

	botrunner "code.veloquix.com/veloquix/botrunner-sdk/go"
)

type order struct {
	ID    int      `json:"id"`
	Items []string `json:"items"`
}

func updates(t *testing.T, c *botrunner.Conversation) (actions, dataUpdates []any) {
	t.Helper()
	parsed := parseJSON(t, response(t, c)).(map[string]any)
	return parsed["actions"].([]any), parsed["dataUpdates"].([]any)
}

func isSDKError(err error) bool {
	var sdkError *botrunner.Error
	return errors.As(err, &sdkError)
}

func TestNothingChangedSendsNoUpdates(t *testing.T) {
	actions, dataUpdates := updates(t, chat(t))

	equal(t, 0, len(actions))
	equal(t, 0, len(dataUpdates))
}

func TestVariablesReadAndConvert(t *testing.T) {
	variables := chat(t).Variables

	equal(t, "gold", variables.Value("customer.tier"))
	equal(t, "", variables.Value("missing"))
	if _, ok := variables.Get("missing"); ok {
		t.Fatal("missing is set")
	}
	if count, ok := variables.Int("FailureCount"); !ok || count != 2 {
		t.Fatalf("FailureCount = %d, %t", count, ok)
	}
	if verified, ok := variables.Bool("user.verified"); !ok || !verified {
		t.Fatalf("user.verified = %t, %t", verified, ok)
	}
	if count, ok := variables.Int("missing"); ok || count != 0 {
		t.Fatalf("missing = %d, %t", count, ok)
	}
	if _, ok := variables.Int("customer.tier"); ok {
		t.Fatal("customer.tier read as a number")
	}
	equal(t, true, variables.Has("pin"))
	equal(t, true, variables.Len() > 0)
	if !strings.Contains(strings.Join(variables.Names(), ","), "order") {
		t.Fatal("order is not among the names")
	}
	equal(t, "1234", variables.All()["pin"])

	var stored order
	if err := variables.JSON("order", &stored); err != nil {
		t.Fatal(err)
	}
	equal(t, order{ID: 42, Items: []string{"tea", "cups"}}, stored)

	if err := variables.JSON("missing", &stored); !errors.Is(err, botrunner.ErrNotSet) {
		t.Fatalf("missing: %v", err)
	}
	if err := variables.JSON("customer.tier", &stored); !isSDKError(err) {
		t.Fatalf("customer.tier: %v", err)
	}
}

func TestVariablesWriteAndRoundTrip(t *testing.T) {
	variables := chat(t).Variables

	if err := variables.SetJSON("order", order{ID: 7, Items: []string{"mug"}}); err != nil {
		t.Fatal(err)
	}
	variables.SetFloat("ratio", 1.5)
	variables.SetBool("flag", true)
	variables.Set("pin", "9999")
	variables.Remove("customer.tier")

	var stored order
	if err := variables.JSON("order", &stored); err != nil {
		t.Fatal(err)
	}
	equal(t, 7, stored.ID)
	equal(t, "1.5", variables.Value("ratio"))
	equal(t, "true", variables.Value("flag"))
	if ratio, ok := variables.Float("ratio"); !ok || ratio != 1.5 {
		t.Fatalf("ratio = %v, %t", ratio, ok)
	}
	equal(t, true, variables.IsSensitive("pin"))
	equal(t, false, variables.Has("customer.tier"))
	equal(t, false, variables.Remove("customer.tier"))
}

func TestVariablesSetWithOptionsReplacesFlags(t *testing.T) {
	c := chat(t)
	c.Variables.SetWithOptions("pin", "1234", botrunner.VariableOptions{ShareWithAgent: true})

	equal(t, false, c.Variables.IsSensitive("pin"))
	equal(t, true, c.Variables.IsSharedWithAgent("pin"))
	_, dataUpdates := updates(t, c)
	equal(t, 1, len(dataUpdates))
}

func TestRemovedVariablesAreNamedInTheOrderTheyArrived(t *testing.T) {
	c := chat(t)
	for _, name := range []string{"order", "pin"} {
		c.Variables.Remove(name)
	}

	_, dataUpdates := updates(t, c)
	equal(t, []any{"pin", "order"}, dataUpdates[0].(map[string]any)["names"].([]any))
}

func TestSettingTheSameValueIsNotAChange(t *testing.T) {
	c := chat(t)
	c.Variables.Set("customer.tier", "gold")
	c.Tags.Add("vip")

	_, dataUpdates := updates(t, c)
	equal(t, 0, len(dataUpdates))
}

func TestTagsBehaveLikeASet(t *testing.T) {
	tags := chat(t).Tags

	equal(t, []string{"billing", "vip"}, tags.All())
	equal(t, true, tags.Has("vip"))
	tags.Add(" ")
	tags.Add("vip")
	equal(t, 2, tags.Len())
	equal(t, true, tags.Remove("vip"))
	equal(t, false, tags.Remove("vip"))
}

func TestLanguageDefaultsAndValidates(t *testing.T) {
	c := call(t)

	equal(t, "en-US", c.Language())
	equal(t, false, c.Variables.Has("CurrentLanguage"))
	if err := c.SetLanguage(botrunner.LangSpanishMexico); err != nil {
		t.Fatal(err)
	}
	equal(t, "es-MX", c.Variables.Value("CurrentLanguage"))
	if err := c.SetLanguage(" "); !isSDKError(err) {
		t.Fatalf("blank language: %v", err)
	}
}

func TestSettingsClearWhenUnset(t *testing.T) {
	c := chat(t)
	c.SetParkingMinutes(20)
	equal(t, 20, c.ParkingMinutes())
	c.SetParkingMinutes(0)
	c.SetTimeZone("  ")

	equal(t, 0, c.ParkingMinutes())
	equal(t, "", c.TimeZone())
	equal(t, false, c.Variables.Has("ParkingMinutes"))
	equal(t, false, c.Variables.Has("TimeZone"))
}

func TestExpectContactsAppendsWithoutDuplicates(t *testing.T) {
	c := chat(t)
	c.ExpectContacts("+15551230001", " Dana@Example.test ", "dana@example.test", "")

	equal(t, "+15551230001,Dana@Example.test", c.Variables.Value("ExpectedContacts"))
}

func TestTextReadsTheCatalogInTheConversationLanguage(t *testing.T) {
	messages := new(botrunner.MessageCatalog).
		Add("greeting", "en-US", "Hello").
		AddAll("greeting", map[string]string{"es-MX": "Hola"})
	c := conversation(t, "requests/chat-answer.json", &botrunner.ParseOptions{Messages: messages})

	equal(t, "Hola", c.Text("greeting"))
	if c.Err() != nil {
		t.Fatal(c.Err())
	}

	equal(t, "", c.Text("farewell"))
	if !isSDKError(c.Err()) {
		t.Fatalf("missing message: %v", c.Err())
	}
	if _, err := c.ResponseJSON(); !isSDKError(err) {
		t.Fatalf("missing message: %v", err)
	}
}

func TestAskOnAChannelThatIsNotOpenFails(t *testing.T) {
	ask := func(c *botrunner.Conversation, channel botrunner.ChannelType) error {
		question := &botrunner.AskQuestion{Message: "Hi?"}
		question.Name = "q"
		question.ChannelType = channel
		c.Add(question)
		_, err := c.ResponseJSON()
		return err
	}

	onCall := call(t)
	if err := ask(onCall, botrunner.ChannelChat); !isSDKError(err) {
		t.Fatalf("chat on a call: %v", err)
	}
	equal(t, 0, len(onCall.Actions()))
	if err := ask(chat(t), botrunner.ChannelPhone); !isSDKError(err) {
		t.Fatalf("phone on a chat: %v", err)
	}
	if err := ask(chat(t), botrunner.ChannelSMS); err != nil {
		t.Fatal(err)
	}
}

func TestIncompleteActionsAreRejected(t *testing.T) {
	c := call(t)
	c.Add(&botrunner.LLMChat{Name: "chat"})

	_, err := c.ResponseJSON()
	if !isSDKError(err) || !strings.Contains(err.Error(), "chat") {
		t.Fatalf("incomplete action: %v", err)
	}

	for _, action := range []botrunner.Action{
		&botrunner.Talk{Name: "x"}, &botrunner.AskQuestion{}, &botrunner.AskAudio{}, &botrunner.PlayAudio{},
		&botrunner.SendDTMF{}, &botrunner.NLPAnalysis{}, &botrunner.LLMOnePass{},
		&botrunner.LLMOnePass{Prompt: &botrunner.Prompt{}}, &botrunner.LLMToolResults{}, nil, (*botrunner.Talk)(nil),
	} {
		c := call(t)
		c.Add(action)
		if _, err := c.ResponseJSON(); !isSDKError(err) {
			t.Fatalf("%T: %v", action, err)
		}
	}
}

func TestPlaceholdersUseBotRunnerSyntax(t *testing.T) {
	equal(t, "$V{name}", botrunner.VariablePlaceholder("name"))
	equal(t, "$S{crm-key}", botrunner.SecretPlaceholder("crm-key"))
}

func TestRouterPicksEventThenStartThenActionThenFallback(t *testing.T) {
	var hit string
	mark := func(name string) botrunner.HandlerFunc {
		return func(context.Context, *botrunner.Conversation) error {
			hit = name
			return nil
		}
	}

	router := botrunner.NewRouter().
		OnEvent(&botrunner.ConversationEnded{}, mark("ended")).
		OnStart(mark("start")).
		On("ask-name", mark("name")).
		Otherwise(mark("fallback"))

	handle := func(c *botrunner.Conversation) {
		t.Helper()
		if err := router.Handle(context.Background(), c); err != nil {
			t.Fatal(err)
		}
	}

	handle(call(t))
	equal(t, "start", hit)

	handle(chat(t))
	equal(t, "name", hit)

	handle(conversation(t, "requests/ready.json", nil))
	equal(t, "fallback", hit)

	ended, err := botrunner.ParseConversation([]byte(
		`{"conversationId":"00000000-0000-0000-0000-000000000001","lastAction":"ask-name","state":{"type":"ConversationEnded","byUser":true}}`), nil)
	if err != nil {
		t.Fatal(err)
	}
	handle(ended)
	equal(t, "ended", hit)

	if err := botrunner.NewRouter().Handle(context.Background(), call(t)); err != nil {
		t.Fatal(err)
	}
}

func TestUnreadableBodiesAreErrors(t *testing.T) {
	for _, body := range []string{"{ nope", "null", `{"state":{"type":"Ready","connectionId":5}}`} {
		if _, err := botrunner.ParseConversation([]byte(body), nil); !isSDKError(err) {
			t.Fatalf("%s: %v", body, err)
		}
	}

	bare, err := botrunner.ParseConversation([]byte("{}"), nil)
	if err != nil {
		t.Fatal(err)
	}
	if _, ok := bare.Event.(*botrunner.UnknownEvent); !ok {
		t.Fatalf("event is %T", bare.Event)
	}
	equal(t, botrunner.ChannelUnknown, bare.Channel)
}
