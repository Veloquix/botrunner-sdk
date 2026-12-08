package botrunner_test

import (
	"encoding/json"
	"fmt"
	"go/ast"
	"go/parser"
	"go/token"
	"slices"
	"strings"
	"testing"

	botrunner "code.veloquix.com/veloquix/botrunner-sdk/go"
)

func typeName(value any) string { return fmt.Sprintf("%T", value) }

func TestSecretsOpenWithTheConversationKey(t *testing.T) {
	var fixture struct {
		Key     string `json:"key"`
		Secrets []struct {
			Name   string `json:"name"`
			Sealed string `json:"sealed"`
			Value  string `json:"value"`
		} `json:"secrets"`
		WrongName struct {
			Name   string `json:"name"`
			Sealed string `json:"sealed"`
		} `json:"wrongName"`
	}
	if err := json.Unmarshal(readFixture(t, "secrets.json"), &fixture); err != nil {
		t.Fatal(err)
	}

	equal(t, 3, len(fixture.Secrets))
	for _, secret := range fixture.Secrets {
		value, err := botrunner.OpenSecret(fixture.Key, secret.Name, secret.Sealed)
		if err != nil {
			t.Fatalf("%s: %v", secret.Name, err)
		}
		equal(t, secret.Value, value)
	}

	if _, err := botrunner.OpenSecret(fixture.Key, fixture.WrongName.Name, fixture.WrongName.Sealed); !isSDKError(err) {
		t.Fatalf("wrong name: %v", err)
	}
	for _, broken := range [][2]string{{"not base64!", fixture.Secrets[0].Sealed}, {fixture.Key, "AAAA"}, {"AAAA", fixture.Secrets[0].Sealed}} {
		if _, err := botrunner.OpenSecret(broken[0], "crm-key", broken[1]); !isSDKError(err) {
			t.Fatalf("%v: %v", broken, err)
		}
	}
}

func TestDatesMatchTheSharedVectors(t *testing.T) {
	var vectors []struct {
		Text      string `json:"text"`
		Earliest  string `json:"earliest"`
		Latest    string `json:"latest"`
		Result    string `json:"result"`
		Date      string `json:"date"`
		Alternate string `json:"alternate"`
	}
	if err := json.Unmarshal(readFixture(t, "dates.json"), &vectors); err != nil {
		t.Fatal(err)
	}
	if len(vectors) == 0 {
		t.Fatal("no vectors")
	}

	parse := func(text string) botrunner.Date {
		var date botrunner.Date
		if text != "" {
			if _, err := fmt.Sscanf(text, "%d-%d-%d", &date.Year, &date.Month, &date.Day); err != nil {
				t.Fatalf("%s: %v", text, err)
			}
		}
		return date
	}

	for _, vector := range vectors {
		output := botrunner.ParseDateDigitsBetween(vector.Text, parse(vector.Earliest), parse(vector.Latest))

		if string(output.Result) != vector.Result {
			t.Errorf("'%s' result: want %s, got %s", vector.Text, vector.Result, output.Result)
		}
		if vector.Date != "" && output.Date.String() != vector.Date {
			t.Errorf("'%s' date: want %s, got %s", vector.Text, vector.Date, output.Date)
		}
		if vector.Alternate != "" && output.Alternate.String() != vector.Alternate {
			t.Errorf("'%s' alternate: want %s, got %s", vector.Text, vector.Alternate, output.Alternate)
		}
	}

	equal(t, botrunner.DateUnparseable, botrunner.ParseDateDigits("1/2/2003").Result)
	equal(t, botrunner.DateResolved, botrunner.ParseDateDigits("01011999").Result)
}

func TestLanguagesMatchTheSharedCatalog(t *testing.T) {
	var catalog []struct {
		Variants []struct {
			Code string `json:"code"`
		} `json:"variants"`
	}
	if err := json.Unmarshal(readFixture(t, "../languages.json"), &catalog); err != nil {
		t.Fatal(err)
	}
	var expected []string
	for _, language := range catalog {
		for _, variant := range language.Variants {
			expected = append(expected, variant.Code)
		}
	}
	slices.Sort(expected)

	// The codes are read from the constants themselves, so a constant can never go missing
	// from LanguageCodes or the other way round.
	file, err := parser.ParseFile(token.NewFileSet(), "languages.go", nil, 0)
	if err != nil {
		t.Fatal(err)
	}
	var constants []string
	ast.Inspect(file, func(node ast.Node) bool {
		declaration, ok := node.(*ast.GenDecl)
		if !ok || declaration.Tok != token.CONST {
			return true
		}
		for _, spec := range declaration.Specs {
			value := spec.(*ast.ValueSpec)
			if !strings.HasPrefix(value.Names[0].Name, "Lang") {
				t.Fatalf("unexpected constant %s", value.Names[0].Name)
			}
			constants = append(constants, strings.Trim(value.Values[0].(*ast.BasicLit).Value, `"`))
		}
		return false
	})
	slices.Sort(constants)

	equal(t, expected, constants)
	equal(t, expected, botrunner.LanguageCodes())
	equal(t, "en-US", botrunner.LangEnglishUnitedStates)
	equal(t, "es-ES", botrunner.LangSpanish)
}

func TestEnumsUseBotRunnerNames(t *testing.T) {
	marshal := func(value any) string {
		data, err := json.Marshal(value)
		if err != nil {
			t.Fatal(err)
		}
		return string(data)
	}

	equal(t, `"SMS"`, marshal(botrunner.ChannelSMS))
	equal(t, `"Unknown"`, marshal(botrunner.ChannelUnknown))
	equal(t, `"DTMFAllowed"`, marshal(botrunner.InputKeypad))
	equal(t, `"BothAllowed"`, marshal(botrunner.InputMode("")))
	equal(t, `"EndOnHangup"`, marshal(botrunner.CloseStrategy("")))

	var channel botrunner.ChannelType
	for text, want := range map[string]botrunner.ChannelType{
		`"sms"`: botrunner.ChannelSMS, `"PHONE"`: botrunner.ChannelPhone, `3`: botrunner.ChannelChat,
		`"Fax"`: botrunner.ChannelUnknown, `"unknown"`: botrunner.ChannelUnknown, `null`: botrunner.ChannelUnknown,
		`99`: botrunner.ChannelUnknown, `{"a":1}`: botrunner.ChannelUnknown,
	} {
		channel = botrunner.ChannelPhone
		if err := json.Unmarshal([]byte(text), &channel); err != nil {
			t.Fatalf("%s: %v", text, err)
		}
		equal(t, want, channel)
	}
}
