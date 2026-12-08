using System.Collections.Generic;
using System.Linq;
using System.Text.Json.Serialization;

namespace Veloquix.BotRunner.Actions;

/// <summary>An intent the text can be classified into.</summary>
public sealed class NlpIntent
{
    public NlpIntent() { }

    public NlpIntent(string name, string description)
    {
        Name = name;
        Description = description;
    }

    public string Name { get; set; }
    public string Description { get; set; }
}

/// <summary>A value to pull out of the text.</summary>
public sealed class NlpEntity
{
    public NlpEntity() { }

    public NlpEntity(string name, string description = null, string dataType = "string", bool required = false)
    {
        Name = name;
        Description = description;
        DataType = dataType;
        Required = required;
    }

    public string Name { get; set; }
    public string Description { get; set; }
    /// <summary>string, integer, number, boolean, or object.</summary>
    public string DataType { get; set; } = "string";
    /// <summary>Restricts the value to one of these.</summary>
    public List<string> AllowedValues { get; set; }
    /// <summary>Nested members when the data type is object.</summary>
    public List<NlpEntity> Properties { get; set; }
    public bool Required { get; set; }
}

/// <summary>
/// Interprets text you already have, without saying anything: follow instructions, pick an intent,
/// extract entities, or any mix. The result arrives as an NlpAnalysisComplete event.
/// </summary>
public sealed class NlpAnalysis : ConnectionAction
{
    public string Text { get; set; }
    /// <summary>What you want to learn about the text, in plain language.</summary>
    public string Instructions { get; set; }
    public List<NlpIntent> Intents { get; set; } = [];
    public List<NlpEntity> Entities { get; set; } = [];
    /// <summary>Set when the text may contain sensitive information.</summary>
    public bool Sensitive { get; set; }
}

/// <summary>
/// Hands a stretch of the conversation to a language model. The model talks with the person, may call
/// the tools in the <see cref="Prompt"/> (LlmToolCalls events, answered with <see cref="LlmToolResults"/>),
/// and finishes with an LlmComplete event carrying one of the expected outcomes. Include a
/// <see cref="RequestInput"/> tool so the model can converse.
/// </summary>
public sealed class LlmChat : ConnectionAction
{
    /// <summary>Identifies the chat in later events; defaults to the action name.</summary>
    public string ChatName { get; set; } = string.Empty;
    /// <summary>Defaults to the channel the conversation is happening on.</summary>
    public ChannelType ChannelType { get; set; }
    [JsonPropertyName("systemPrompt")]
    public Prompt Prompt { get; set; }
    /// <summary>The person's words that start the chat, typically the answer that led you here.</summary>
    public string InitialMessage { get; set; }
    /// <summary>The most turns the model may take before the chat is failed.</summary>
    public int MaxRounds { get; set; } = 5;
    /// <summary>Set when the chat may involve sensitive information.</summary>
    public bool Sensitive { get; set; }
    /// <summary>Whether the person may answer the model on a different channel.</summary>
    public bool AllowOmnichannel { get; set; }
    /// <summary>Substitutions applied to everything the model says.</summary>
    [JsonPropertyName("regexReplacements")]
    public List<Replacement> Replacements { get; set; } = [];
    /// <summary>Substitutions applied to speech only, never to chat text or the transcript.</summary>
    [JsonPropertyName("spokenRegexReplacements")]
    public List<Replacement> SpokenReplacements { get; set; } = [];
    /// <summary>A specific speech voice; leave empty for the default.</summary>
    public string Voice { get; set; } = string.Empty;
}

/// <summary>
/// One input, one answer, no conversation: the model never speaks to the person. It may call tools and
/// then returns one of the expected outcomes as an LlmComplete event. Good for a judgement call inside
/// a scripted bot.
/// </summary>
public sealed class LlmOnePass : ConnectionAction
{
    /// <summary>Identifies the run in later events; defaults to the action name.</summary>
    public string ChatName { get; set; } = string.Empty;
    [JsonPropertyName("systemPrompt")]
    public Prompt Prompt { get; set; }
    /// <summary>The text to process.</summary>
    public string Input { get; set; }
    /// <summary>The most tool rounds before the run is failed.</summary>
    public int MaxRounds { get; set; } = 3;
    /// <summary>Set when the run may involve sensitive information.</summary>
    public bool Sensitive { get; set; }
}

/// <summary>Your answer to an LlmToolCalls event: one result per call. The chat then continues.</summary>
public sealed class LlmToolResults : ConnectionAction
{
    public string ChatName { get; set; }
    public List<ToolResult> Results { get; set; } = [];
}

/// <summary>What one function returned, or why it could not run.</summary>
public sealed class ToolResult
{
    public ToolResult() { }

    public ToolResult(string name, Dictionary<string, string> values)
    {
        Name = name;
        Values = values;
    }

    /// <summary>A result reporting that the function could not run; the model is told.</summary>
    public static ToolResult Failed(string name, string error) => new() { Name = name, Error = error };

    public string Name { get; set; }
    /// <summary>The returned values, keyed by the response names the function declared.</summary>
    public Dictionary<string, string> Values { get; set; } = [];
    public string Error { get; set; }
}

/// <summary>A regular-expression substitution; matching is case-insensitive.</summary>
public sealed class Replacement
{
    public Replacement() { }

    public Replacement(string regex, string replacement)
    {
        Regex = regex;
        Value = replacement;
    }

    public string Regex { get; set; }
    [JsonPropertyName("replacement")]
    public string Value { get; set; }
}

/// <summary>
/// What an LLM chat is for. You describe the job; BotRunner writes the actual prompt. Use
/// <see cref="PromptFile"/> to keep the description in a file attached to the application instead.
/// </summary>
[JsonPolymorphic(TypeDiscriminatorPropertyName = "type")]
[JsonDerivedType(typeof(Prompt), "SystemPrompt")]
[JsonDerivedType(typeof(PromptFile), "SystemPromptFile")]
public class Prompt
{
    /// <summary>What the model is trying to get done for the person.</summary>
    public string Topic { get; set; }
    /// <summary>How the model should behave while doing it.</summary>
    public string Role { get; set; }
    /// <summary>Reference material the model can draw on.</summary>
    public Documentation Documentation { get; set; }
    [JsonPropertyName("allowedTools")]
    public List<Tool> Tools { get; set; } = [];
    /// <summary>The ways the chat can finish. The model picks one and fills in its data.</summary>
    [JsonPropertyName("expectedOutcomes")]
    public List<ExpectedOutcome> Outcomes { get; set; } = [];
    /// <summary>Facts about this conversation to hand to the model.</summary>
    [JsonPropertyName("providedProperties")]
    public List<Field> Properties { get; set; } = [];
    public int MaxSeconds { get; set; } = 35;
    public int MaxTotalRounds { get; set; } = 12;
    public int MaxInteractiveRounds { get; set; } = 5;
}

/// <summary>
/// A <see cref="Prompt"/> kept in a JSON file attached to the application. The file's contents replace
/// every other property.
/// </summary>
public sealed class PromptFile : Prompt
{
    public PromptFile() { }

    public PromptFile(string path)
    {
        Path = path;
    }

    /// <summary>The file's path, as listed in <see cref="Conversation.Files"/>.</summary>
    public string Path { get; set; }
}

/// <summary>Reference material for the model, written inline.</summary>
[JsonPolymorphic(TypeDiscriminatorPropertyName = "type")]
[JsonDerivedType(typeof(Documentation), "Documentation")]
[JsonDerivedType(typeof(DocumentationFile), "DocumentationFile")]
public class Documentation
{
    public Documentation() { }

    public Documentation(string text)
    {
        Text = text;
    }

    [JsonPropertyName("rawText")]
    public string Text { get; set; }

    /// <summary>Lets a plain string be used wherever documentation is expected.</summary>
    public static implicit operator Documentation(string text) => new(text);
}

/// <summary>Reference material read from a file attached to the application.</summary>
public sealed class DocumentationFile : Documentation
{
    public DocumentationFile() { }

    public DocumentationFile(string path)
    {
        Path = path;
    }

    /// <summary>The file's path, as listed in <see cref="Conversation.Files"/>.</summary>
    public string Path { get; set; }
}

/// <summary>Something the model can use during a chat. The description tells it when.</summary>
[JsonPolymorphic(TypeDiscriminatorPropertyName = "type")]
[JsonDerivedType(typeof(RequestInput), "RequestInput")]
[JsonDerivedType(typeof(DocumentSearch), "RAG")]
[JsonDerivedType(typeof(FunctionCall), "FunctionCall")]
public abstract class Tool
{
    public string Name { get; set; }
    public string Description { get; set; }
}

/// <summary>Lets the model talk with the person. Without it the model can only use tools and finish.</summary>
public sealed class RequestInput : Tool
{
    public RequestInput()
    {
        Name = "RequestInput";
        Description = "Ask the user a question and wait for their reply.";
    }
}

/// <summary>Lets the model search a document collection. Set the collection name, search tags, or both.</summary>
public sealed class DocumentSearch : Tool
{
    public string CollectionName { get; set; }
    public List<string> SearchTags { get; set; }
}

/// <summary>
/// A function your bot implements. When the model calls it you receive an LlmToolCalls event with the
/// parameters it chose; answer with <see cref="LlmToolResults"/>.
/// </summary>
public sealed class FunctionCall : Tool
{
    public List<TypedField> Parameters { get; set; } = [];
    public string ResponseDescription { get; set; }
    public List<TypedField> ResponseValues { get; set; } = [];
}

/// <summary>A named thing with a description the model reads.</summary>
public class Field
{
    public Field() { }

    public Field(string name, string description)
    {
        Name = name;
        Description = description;
    }

    public string Name { get; set; }
    public string Description { get; set; }
}

/// <summary>A <see cref="Field"/> with a data type such as string, int or boolean.</summary>
public sealed class TypedField : Field
{
    public TypedField() { }

    public TypedField(string name, string description, string dataType = "string") : base(name, description)
    {
        DataType = dataType;
    }

    public string DataType { get; set; } = "string";
}

/// <summary>
/// One way an LLM chat can finish. The code comes back on the LlmComplete event so you can branch on it.
/// </summary>
public sealed class ExpectedOutcome
{
    public string Code { get; set; }
    public string Name { get; set; }
    public string Description { get; set; }
    public OutcomeData Data { get; set; }

    /// <summary>An outcome that returns a piece of text; <paramref name="howToPopulate"/> tells the model what to put in it.</summary>
    public static ExpectedOutcome Text(string code, string name, string description, string howToPopulate = null)
        => new() { Code = code, Name = name, Description = description, Data = new TextOutcomeData { HowToPopulate = howToPopulate } };

    /// <summary>An outcome that returns named values.</summary>
    public static ExpectedOutcome Values(string code, string name, string description, params Field[] values)
        => new() { Code = code, Name = name, Description = description, Data = new ValuesOutcomeData { Values = values.ToList() } };

    /// <summary>An outcome that returns a JSON document matching the JSON schema you give.</summary>
    public static ExpectedOutcome Json(string code, string name, string description, string schema)
        => new() { Code = code, Name = name, Description = description, Data = new JsonOutcomeData { Schema = schema } };

    /// <summary>An outcome that returns a JSON object with the listed properties.</summary>
    public static ExpectedOutcome Json(string code, string name, string description, params TypedField[] properties)
        => new() { Code = code, Name = name, Description = description, Data = new JsonOutcomeData { Properties = properties.ToList() } };
}

/// <summary>The shape of the data an outcome returns.</summary>
[JsonPolymorphic(TypeDiscriminatorPropertyName = "type")]
[JsonDerivedType(typeof(TextOutcomeData), "StringOutcomeData")]
[JsonDerivedType(typeof(ValuesOutcomeData), "KVPsOutcomeData")]
[JsonDerivedType(typeof(JsonOutcomeData), "JSONOutcomeData")]
public abstract class OutcomeData;

/// <summary>The outcome returns a piece of text.</summary>
public sealed class TextOutcomeData : OutcomeData
{
    /// <summary>Tells the model what to put in the text.</summary>
    public string HowToPopulate { get; set; }
}

/// <summary>The outcome returns a set of named values.</summary>
public sealed class ValuesOutcomeData : OutcomeData
{
    [JsonPropertyName("kvPs")]
    public List<Field> Values { get; set; } = [];
}

/// <summary>The outcome returns a JSON document.</summary>
public sealed class JsonOutcomeData : OutcomeData
{
    /// <summary>A full JSON schema for the response. Use this or <see cref="Properties"/>, not both.</summary>
    public string Schema { get; set; }
    public List<TypedField> Properties { get; set; } = [];
}
