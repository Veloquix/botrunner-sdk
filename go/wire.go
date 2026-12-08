package botrunner

import (
	"bytes"
	"encoding/json"
	"errors"
)

// Variable names and constants BotRunner gives special meaning to.
const (
	defaultLanguage = "en-US"
	audioFormat     = "Raw16bit8kPCM"
	llmFailureCode  = "FAILURE"
	zeroID          = "00000000-0000-0000-0000-000000000000"

	varCurrentLanguage        = "CurrentLanguage"
	varFailureCount           = "FailureCount"
	varSaveCustomerHistory    = "SaveCustomerHistory"
	varCustomerHistoryDetails = "CustomerHistoryDetails"
	varParkConversation       = "ParkConversation"
	varParkingMinutes         = "ParkingMinutes"
	varExpectedContacts       = "ExpectedContacts"
	varTimeZone               = "TimeZone"

	varUserVerified        = "user.verified"
	varUserID              = "user.id"
	varUserName            = "user.name"
	varUserEmail           = "user.email"
	varUserPhone           = "user.phone"
	varUserLocale          = "user.locale"
	varUserAttributePrefix = "user.attr."

	varSenderChannel = "omni.channel"
	varSenderAddress = "omni.from"
	varSenderSubject = "omni.subject"
	varSenderCode    = "omni.code"
	varPageURL       = "omni.url"
	varPageSource    = "omni.source"
	varPagePath      = "omni.path"
)

// wireVariable is a variable as BotRunner sends and receives it.
type wireVariable struct {
	Value            string `json:"value"`
	IsSensitive      bool   `json:"isSensitive"`
	AvailableToAgent bool   `json:"availableToAgent"`
}

// wireVariables reads the variables object while remembering the order BotRunner sent them in.
type wireVariables struct {
	names  []string
	byName map[string]wireVariable
}

// UnmarshalJSON reads the object key by key; a null entry is skipped.
func (v *wireVariables) UnmarshalJSON(data []byte) error {
	decoder := json.NewDecoder(bytes.NewReader(data))
	start, err := decoder.Token()
	if err != nil {
		return err
	}
	if start == nil {
		return nil
	}
	if start != json.Delim('{') {
		return errors.New("variables must be an object")
	}

	v.byName = map[string]wireVariable{}
	for decoder.More() {
		key, err := decoder.Token()
		if err != nil {
			return err
		}
		name, _ := key.(string)

		var variable *wireVariable
		if err := decoder.Decode(&variable); err != nil {
			return err
		}
		if variable == nil {
			continue
		}
		if _, seen := v.byName[name]; !seen {
			v.names = append(v.names, name)
		}
		v.byName[name] = *variable
	}
	return nil
}

type wireConnection struct {
	ID       string    `json:"id"`
	Channels *Channels `json:"channels"`
}

// wireRequest is the body of a webhook call from BotRunner.
type wireRequest struct {
	ConversationID      string           `json:"conversationId"`
	ConnectionID        string           `json:"connectionId"`
	CurrentChannels     *Channels        `json:"currentChannels"`
	PrimaryConnection   *wireConnection  `json:"primaryConnection"`
	SecondaryConnection *wireConnection  `json:"secondaryConnection"`
	Variables           wireVariables    `json:"variables"`
	Transcript          []TranscriptLine `json:"transcript"`
	IsActive            bool             `json:"isActive"`
	Tags                []string         `json:"tags"`
	LastAction          string           `json:"lastAction"`
	State               json.RawMessage  `json:"state"`
	BotRunnerURL        string           `json:"botRunnerUrl"`
	SecretNames         []string         `json:"secretNames"`
	SecretKey           string           `json:"secretKey"`
	Files               []string         `json:"files"`
	CustomerHistory     *CustomerHistory `json:"customerHistory"`
}

// wireResponse is the body the bot answers a webhook call with.
type wireResponse struct {
	ConversationID string   `json:"conversationId"`
	Actions        []Action `json:"actions"`
	DataUpdates    []any    `json:"dataUpdates"`
}

type wireSetVariables struct {
	Type      string                  `json:"type"`
	Variables map[string]wireVariable `json:"variables"`
}

type wireNames struct {
	Type  string   `json:"type"`
	Names []string `json:"names"`
}

type wireTags struct {
	Type string   `json:"type"`
	Tags []string `json:"tags"`
}

// idOrZero writes an unset id the way BotRunner expects it.
func idOrZero(id string) string {
	if id == "" {
		return zeroID
	}
	return id
}

// list makes sure an unset list is written as an empty array.
func list[T any](items []T) []T {
	if items == nil {
		return []T{}
	}
	return items
}

func orDefault[T comparable](value, fallback T) T {
	var zero T
	if value == zero {
		return fallback
	}
	return value
}
