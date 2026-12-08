package botrunner

import (
	"encoding/json"
	"time"
)

// NLPIntent is an intent the text can be classified into.
type NLPIntent struct {
	Name        string `json:"name,omitempty"`
	Description string `json:"description,omitempty"`
}

// NLPEntity is a value to pull out of the text.
type NLPEntity struct {
	Name        string
	Description string
	// DataType is string, integer, number, boolean, or object; empty means string.
	DataType string
	// AllowedValues restricts the value to one of these.
	AllowedValues []string
	// Properties are the nested members when the data type is object.
	Properties []NLPEntity
	Required   bool
}

// MarshalJSON writes the entity as BotRunner expects it.
func (e NLPEntity) MarshalJSON() ([]byte, error) {
	return json.Marshal(struct {
		Name          string      `json:"name,omitempty"`
		Description   string      `json:"description,omitempty"`
		DataType      string      `json:"dataType"`
		AllowedValues []string    `json:"allowedValues,omitempty"`
		Properties    []NLPEntity `json:"properties,omitempty"`
		Required      bool        `json:"required"`
	}{
		Name: e.Name, Description: e.Description, DataType: orDefault(e.DataType, "string"),
		AllowedValues: e.AllowedValues, Properties: e.Properties, Required: e.Required,
	})
}

// NLPAnalysis interprets text you already have, without saying anything: follow instructions,
// pick an intent, extract entities, or any mix. The result arrives as an NLPAnalysisComplete
// event.
type NLPAnalysis struct {
	Name         string
	ConnectionID string
	Text         string
	// Instructions say what you want to learn about the text, in plain language.
	Instructions string
	Intents      []NLPIntent
	Entities     []NLPEntity
	// Sensitive is set when the text may contain sensitive information.
	Sensitive bool
}

// ActionName returns the action's name.
func (a *NLPAnalysis) ActionName() string { return a.Name }

func (a *NLPAnalysis) missing() string {
	if a.Text == "" {
		return "text"
	}
	return ""
}

// MarshalJSON writes the action as BotRunner expects it.
func (a *NLPAnalysis) MarshalJSON() ([]byte, error) {
	return json.Marshal(struct {
		Type         string      `json:"type"`
		Text         string      `json:"text"`
		Instructions string      `json:"instructions,omitempty"`
		Intents      []NLPIntent `json:"intents"`
		Entities     []NLPEntity `json:"entities"`
		Sensitive    bool        `json:"sensitive"`
		ConnectionID string      `json:"connectionId"`
		Name         string      `json:"name,omitempty"`
	}{
		Type: "NLPAnalysis", Text: a.Text, Instructions: a.Instructions, Intents: list(a.Intents),
		Entities: list(a.Entities), Sensitive: a.Sensitive, ConnectionID: idOrZero(a.ConnectionID), Name: a.Name,
	})
}

// LLMChat hands a stretch of the conversation to a language model. The model talks with the
// person, may call the tools in the Prompt (LLMToolCalls events, answered with
// [LLMToolResults]), and finishes with an LLMComplete event carrying one of the expected
// outcomes. Include a [RequestInput] tool so the model can converse.
type LLMChat struct {
	Name         string
	ConnectionID string
	// ChatName identifies the chat in later events; defaults to the action name.
	ChatName string
	// ChannelType defaults to the channel the conversation is happening on.
	ChannelType ChannelType
	Prompt      *Prompt
	// InitialMessage is the person's words that start the chat, typically the answer that led
	// you here.
	InitialMessage string
	// MaxRounds is the most turns the model may take before the chat is failed; zero means 5.
	MaxRounds int
	// Sensitive is set when the chat may involve sensitive information.
	Sensitive bool
	// AllowOmnichannel lets the person answer the model on a different channel.
	AllowOmnichannel bool
	// Replacements are substitutions applied to everything the model says.
	Replacements []Replacement
	// SpokenReplacements are substitutions applied to speech only, never to chat text or the
	// transcript.
	SpokenReplacements []Replacement
	// Voice is a specific speech voice; leave empty for the default.
	Voice string
}

// ActionName returns the action's name.
func (a *LLMChat) ActionName() string { return a.Name }

func (a *LLMChat) missing() string {
	if a.Prompt == nil {
		return "a prompt"
	}
	return ""
}

// MarshalJSON writes the action as BotRunner expects it.
func (a *LLMChat) MarshalJSON() ([]byte, error) {
	return json.Marshal(struct {
		Type               string        `json:"type"`
		ChatName           string        `json:"chatName"`
		ChannelType        ChannelType   `json:"channelType"`
		Prompt             *Prompt       `json:"systemPrompt,omitempty"`
		InitialMessage     string        `json:"initialMessage,omitempty"`
		MaxRounds          int           `json:"maxRounds"`
		Sensitive          bool          `json:"sensitive"`
		AllowOmnichannel   bool          `json:"allowOmnichannel"`
		Replacements       []Replacement `json:"regexReplacements"`
		SpokenReplacements []Replacement `json:"spokenRegexReplacements"`
		Voice              string        `json:"voice"`
		ConnectionID       string        `json:"connectionId"`
		Name               string        `json:"name,omitempty"`
	}{
		Type: "LLMHandling", ChatName: a.ChatName, ChannelType: a.ChannelType, Prompt: a.Prompt,
		InitialMessage: a.InitialMessage, MaxRounds: orDefault(a.MaxRounds, 5), Sensitive: a.Sensitive,
		AllowOmnichannel: a.AllowOmnichannel, Replacements: list(a.Replacements),
		SpokenReplacements: list(a.SpokenReplacements), Voice: a.Voice,
		ConnectionID: idOrZero(a.ConnectionID), Name: a.Name,
	})
}

// LLMOnePass is one input, one answer, no conversation: the model never speaks to the person.
// It may call tools and then returns one of the expected outcomes as an LLMComplete event. Good
// for a judgement call inside a scripted bot.
type LLMOnePass struct {
	Name         string
	ConnectionID string
	// ChatName identifies the run in later events; defaults to the action name.
	ChatName string
	Prompt   *Prompt
	// Input is the text to process.
	Input string
	// MaxRounds is the most tool rounds before the run is failed; zero means 3.
	MaxRounds int
	// Sensitive is set when the run may involve sensitive information.
	Sensitive bool
}

// ActionName returns the action's name.
func (a *LLMOnePass) ActionName() string { return a.Name }

func (a *LLMOnePass) missing() string {
	switch {
	case a.Prompt == nil:
		return "a prompt"
	case a.Input == "":
		return "input"
	}
	return ""
}

// MarshalJSON writes the action as BotRunner expects it.
func (a *LLMOnePass) MarshalJSON() ([]byte, error) {
	return json.Marshal(struct {
		Type         string  `json:"type"`
		ChatName     string  `json:"chatName"`
		Prompt       *Prompt `json:"systemPrompt,omitempty"`
		Input        string  `json:"input"`
		MaxRounds    int     `json:"maxRounds"`
		Sensitive    bool    `json:"sensitive"`
		ConnectionID string  `json:"connectionId"`
		Name         string  `json:"name,omitempty"`
	}{
		Type: "LLMOnePass", ChatName: a.ChatName, Prompt: a.Prompt, Input: a.Input,
		MaxRounds: orDefault(a.MaxRounds, 3), Sensitive: a.Sensitive,
		ConnectionID: idOrZero(a.ConnectionID), Name: a.Name,
	})
}

// LLMToolResults is your answer to an LLMToolCalls event: one result per call. The chat then
// continues.
type LLMToolResults struct {
	Name         string
	ConnectionID string
	ChatName     string
	Results      []ToolResult
}

// ActionName returns the action's name.
func (a *LLMToolResults) ActionName() string { return a.Name }

func (a *LLMToolResults) missing() string {
	if a.ChatName == "" {
		return "a chat name"
	}
	return ""
}

// MarshalJSON writes the action as BotRunner expects it.
func (a *LLMToolResults) MarshalJSON() ([]byte, error) {
	return json.Marshal(struct {
		Type         string       `json:"type"`
		ChatName     string       `json:"chatName"`
		Results      []ToolResult `json:"results"`
		ConnectionID string       `json:"connectionId"`
		Name         string       `json:"name,omitempty"`
	}{
		Type: "LLMToolResults", ChatName: a.ChatName, Results: list(a.Results),
		ConnectionID: idOrZero(a.ConnectionID), Name: a.Name,
	})
}

// ToolResult is what one function returned, or why it could not run.
type ToolResult struct {
	Name string
	// Values are the returned values, keyed by the response names the function declared.
	Values map[string]string
	// Error reports that the function could not run; the model is told.
	Error string
}

// MarshalJSON writes the result as BotRunner expects it.
func (r ToolResult) MarshalJSON() ([]byte, error) {
	values := r.Values
	if values == nil {
		values = map[string]string{}
	}
	return json.Marshal(struct {
		Name   string            `json:"name,omitempty"`
		Values map[string]string `json:"values"`
		Error  string            `json:"error,omitempty"`
	}{Name: r.Name, Values: values, Error: r.Error})
}

// Replacement is a regular-expression substitution; matching is case-insensitive.
type Replacement struct {
	Regex string `json:"regex,omitempty"`
	Value string `json:"replacement,omitempty"`
}

// Prompt is what an LLM chat is for. You describe the job; BotRunner writes the actual prompt.
// Set Path instead to keep the description in a JSON file attached to the application; the
// file's contents then replace every other field.
type Prompt struct {
	// Path is the path of a prompt file, as listed in [Conversation.Files].
	Path string
	// Topic is what the model is trying to get done for the person.
	Topic string
	// Role is how the model should behave while doing it.
	Role string
	// Documentation is reference material the model can draw on.
	Documentation *Documentation
	Tools         []Tool
	// Outcomes are the ways the chat can finish. The model picks one and fills in its data.
	Outcomes []ExpectedOutcome
	// Properties are facts about this conversation to hand to the model.
	Properties []Field
	// MaxDuration is in whole seconds; zero means 35 seconds.
	MaxDuration time.Duration
	// MaxTotalRounds of zero means 12.
	MaxTotalRounds int
	// MaxInteractiveRounds of zero means 5.
	MaxInteractiveRounds int
}

// MarshalJSON writes the prompt as BotRunner expects it.
func (p *Prompt) MarshalJSON() ([]byte, error) {
	typeName := "SystemPrompt"
	if p.Path != "" {
		typeName = "SystemPromptFile"
	}
	return json.Marshal(struct {
		Type                 string            `json:"type"`
		Path                 string            `json:"path,omitempty"`
		Topic                string            `json:"topic,omitempty"`
		Role                 string            `json:"role,omitempty"`
		Documentation        *Documentation    `json:"documentation,omitempty"`
		Tools                []Tool            `json:"allowedTools"`
		Outcomes             []ExpectedOutcome `json:"expectedOutcomes"`
		Properties           []Field           `json:"providedProperties"`
		MaxSeconds           int               `json:"maxSeconds"`
		MaxTotalRounds       int               `json:"maxTotalRounds"`
		MaxInteractiveRounds int               `json:"maxInteractiveRounds"`
	}{
		Type: typeName, Path: p.Path, Topic: p.Topic, Role: p.Role, Documentation: p.Documentation,
		Tools: list(p.Tools), Outcomes: list(p.Outcomes), Properties: list(p.Properties),
		MaxSeconds: seconds(p.MaxDuration, 35), MaxTotalRounds: orDefault(p.MaxTotalRounds, 12),
		MaxInteractiveRounds: orDefault(p.MaxInteractiveRounds, 5),
	})
}

// Documentation is reference material for the model: written inline as Text, or read from a
// file attached to the application when Path is set.
type Documentation struct {
	Text string
	// Path is the path of a file, as listed in [Conversation.Files].
	Path string
}

// MarshalJSON writes the documentation as BotRunner expects it.
func (d *Documentation) MarshalJSON() ([]byte, error) {
	typeName := "Documentation"
	if d.Path != "" {
		typeName = "DocumentationFile"
	}
	return json.Marshal(struct {
		Type string `json:"type"`
		Path string `json:"path,omitempty"`
		Text string `json:"rawText,omitempty"`
	}{Type: typeName, Path: d.Path, Text: d.Text})
}

// Tool is something the model can use during a chat: *RequestInput, *DocumentSearch or
// *FunctionCall. The description tells the model when to use it.
type Tool interface {
	isTool()
}

// RequestInput lets the model talk with the person. Without it the model can only use tools
// and finish. The name and description have sensible defaults when left empty.
type RequestInput struct {
	Name        string
	Description string
}

func (*RequestInput) isTool() {}

// MarshalJSON writes the tool as BotRunner expects it.
func (t *RequestInput) MarshalJSON() ([]byte, error) {
	return json.Marshal(struct {
		Type        string `json:"type"`
		Name        string `json:"name"`
		Description string `json:"description"`
	}{
		Type: "RequestInput", Name: orDefault(t.Name, "RequestInput"),
		Description: orDefault(t.Description, "Ask the user a question and wait for their reply."),
	})
}

// DocumentSearch lets the model search a document collection. Set the collection name, search
// tags, or both.
type DocumentSearch struct {
	Name           string
	Description    string
	CollectionName string
	SearchTags     []string
}

func (*DocumentSearch) isTool() {}

// MarshalJSON writes the tool as BotRunner expects it.
func (t *DocumentSearch) MarshalJSON() ([]byte, error) {
	return json.Marshal(struct {
		Type           string   `json:"type"`
		CollectionName string   `json:"collectionName,omitempty"`
		SearchTags     []string `json:"searchTags,omitempty"`
		Name           string   `json:"name,omitempty"`
		Description    string   `json:"description,omitempty"`
	}{Type: "RAG", CollectionName: t.CollectionName, SearchTags: t.SearchTags, Name: t.Name, Description: t.Description})
}

// FunctionCall is a function your bot implements. When the model calls it you receive an
// LLMToolCalls event with the parameters it chose; answer with [LLMToolResults].
type FunctionCall struct {
	Name                string
	Description         string
	Parameters          []TypedField
	ResponseDescription string
	ResponseValues      []TypedField
}

func (*FunctionCall) isTool() {}

// MarshalJSON writes the tool as BotRunner expects it.
func (t *FunctionCall) MarshalJSON() ([]byte, error) {
	return json.Marshal(struct {
		Type                string       `json:"type"`
		Parameters          []TypedField `json:"parameters"`
		ResponseDescription string       `json:"responseDescription,omitempty"`
		ResponseValues      []TypedField `json:"responseValues"`
		Name                string       `json:"name,omitempty"`
		Description         string       `json:"description,omitempty"`
	}{
		Type: "FunctionCall", Parameters: list(t.Parameters), ResponseDescription: t.ResponseDescription,
		ResponseValues: list(t.ResponseValues), Name: t.Name, Description: t.Description,
	})
}

// Field is a named thing with a description the model reads.
type Field struct {
	Name        string `json:"name,omitempty"`
	Description string `json:"description,omitempty"`
}

// TypedField is a [Field] with a data type such as string, int or boolean; empty means string.
type TypedField struct {
	Name        string
	Description string
	DataType    string
}

// MarshalJSON writes the field as BotRunner expects it.
func (f TypedField) MarshalJSON() ([]byte, error) {
	return json.Marshal(struct {
		DataType    string `json:"dataType"`
		Name        string `json:"name,omitempty"`
		Description string `json:"description,omitempty"`
	}{DataType: orDefault(f.DataType, "string"), Name: f.Name, Description: f.Description})
}

// ExpectedOutcome is one way an LLM chat can finish. The code comes back on the LLMComplete
// event so you can branch on it. Build one with [TextOutcome], [ValuesOutcome], [JSONOutcome]
// or [JSONSchemaOutcome].
type ExpectedOutcome struct {
	Code        string      `json:"code,omitempty"`
	Name        string      `json:"name,omitempty"`
	Description string      `json:"description,omitempty"`
	Data        OutcomeData `json:"data,omitempty"`
}

// TextOutcome returns an outcome that returns a piece of text; howToPopulate tells the model
// what to put in it and may be empty.
func TextOutcome(code, name, description, howToPopulate string) ExpectedOutcome {
	return ExpectedOutcome{Code: code, Name: name, Description: description, Data: &TextOutcomeData{HowToPopulate: howToPopulate}}
}

// ValuesOutcome returns an outcome that returns named values.
func ValuesOutcome(code, name, description string, values ...Field) ExpectedOutcome {
	return ExpectedOutcome{Code: code, Name: name, Description: description, Data: &ValuesOutcomeData{Values: values}}
}

// JSONOutcome returns an outcome that returns a JSON object with the listed properties.
func JSONOutcome(code, name, description string, properties ...TypedField) ExpectedOutcome {
	return ExpectedOutcome{Code: code, Name: name, Description: description, Data: &JSONOutcomeData{Properties: properties}}
}

// JSONSchemaOutcome returns an outcome that returns a JSON document matching the JSON schema
// you give.
func JSONSchemaOutcome(code, name, description, schema string) ExpectedOutcome {
	return ExpectedOutcome{Code: code, Name: name, Description: description, Data: &JSONOutcomeData{Schema: schema}}
}

// OutcomeData is the shape of the data an outcome returns: *TextOutcomeData, *ValuesOutcomeData
// or *JSONOutcomeData.
type OutcomeData interface {
	isOutcomeData()
}

// TextOutcomeData is the data of an outcome that returns a piece of text.
type TextOutcomeData struct {
	// HowToPopulate tells the model what to put in the text.
	HowToPopulate string
}

func (*TextOutcomeData) isOutcomeData() {}

// MarshalJSON writes the data as BotRunner expects it.
func (d *TextOutcomeData) MarshalJSON() ([]byte, error) {
	return json.Marshal(struct {
		Type          string `json:"type"`
		HowToPopulate string `json:"howToPopulate,omitempty"`
	}{Type: "StringOutcomeData", HowToPopulate: d.HowToPopulate})
}

// ValuesOutcomeData is the data of an outcome that returns named values.
type ValuesOutcomeData struct {
	Values []Field
}

func (*ValuesOutcomeData) isOutcomeData() {}

// MarshalJSON writes the data as BotRunner expects it.
func (d *ValuesOutcomeData) MarshalJSON() ([]byte, error) {
	return json.Marshal(struct {
		Type   string  `json:"type"`
		Values []Field `json:"kvPs"`
	}{Type: "KVPsOutcomeData", Values: list(d.Values)})
}

// JSONOutcomeData is the data of an outcome that returns a JSON document.
type JSONOutcomeData struct {
	// Schema is a full JSON schema for the response. Use this or Properties, not both.
	Schema     string
	Properties []TypedField
}

func (*JSONOutcomeData) isOutcomeData() {}

// MarshalJSON writes the data as BotRunner expects it.
func (d *JSONOutcomeData) MarshalJSON() ([]byte, error) {
	return json.Marshal(struct {
		Type       string       `json:"type"`
		Schema     string       `json:"schema,omitempty"`
		Properties []TypedField `json:"properties"`
	}{Type: "JSONOutcomeData", Schema: d.Schema, Properties: list(d.Properties)})
}
