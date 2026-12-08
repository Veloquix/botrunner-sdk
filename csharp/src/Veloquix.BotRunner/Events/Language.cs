using System.Collections.Generic;
using System.Linq;
using System.Text.Json.Serialization;
using Veloquix.BotRunner.Internal;

namespace Veloquix.BotRunner.Events;

/// <summary>An LLM chat or one-pass run finished; see <see cref="Outcome"/>.</summary>
public sealed class LlmComplete : BotEvent
{
    public string ChatName { get; set; }
    public LlmOutcome Outcome { get; set; }
    public List<TranscriptLine> Transcript { get; set; } = [];
}

/// <summary>
/// How an LLM chat finished: one of the outcome codes you declared, with whatever data that outcome
/// carries, or a failure.
/// </summary>
public sealed class LlmOutcome
{
    public string Code { get; set; }

    /// <summary>The text of a text outcome, or the reason for a failure.</summary>
    [JsonPropertyName("data")]
    public string Text { get; set; }

    /// <summary>The JSON document of a JSON outcome.</summary>
    public string Json { get; set; }

    [JsonInclude]
    [JsonPropertyName("kvPs")]
    internal List<KeyValue> Pairs { get; set; }

    /// <summary>The named values of a values outcome; empty otherwise.</summary>
    [JsonIgnore]
    public IReadOnlyDictionary<string, string> Values
        => (Pairs ?? []).Where(p => p.Key != null).GroupBy(p => p.Key).ToDictionary(g => g.Key, g => g.Last().Value);

    /// <summary>True when the model gave up or the chat could not be completed.</summary>
    [JsonIgnore]
    public bool IsFailure => Code == WellKnown.LlmFailureCode;

    internal sealed class KeyValue
    {
        public string Key { get; set; }
        public string Value { get; set; }
    }
}

/// <summary>
/// The model wants your functions run before it continues. Run them and answer with an LlmToolResults
/// action naming the same chat; the chat is paused until you do.
/// </summary>
public sealed class LlmToolCalls : BotEvent
{
    public string ChatName { get; set; }
    public List<ToolCall> Calls { get; set; } = [];
}

/// <summary>One function the model wants run.</summary>
public sealed class ToolCall
{
    public string Name { get; set; }
    /// <summary>The values the model chose, by parameter name.</summary>
    public Dictionary<string, string> Parameters { get; set; } = [];
}

/// <summary>The result of an NlpAnalysis action. Members you did not ask for are null.</summary>
public sealed class NlpAnalysisComplete : BotEvent
{
    /// <summary>The name of the analysis this answers.</summary>
    public string Name { get; set; }
    public string Judgment { get; set; }
    /// <summary>The reply to the instructions you gave.</summary>
    [JsonPropertyName("answer")]
    public string Reply { get; set; }
    /// <summary>One of the intents you offered, or "none".</summary>
    public string Intent { get; set; }
    /// <summary>Extracted values by entity name; nested values are JSON text.</summary>
    public Dictionary<string, string> Entities { get; set; } = [];
    public NlpConfidence Confidence { get; set; }
    /// <summary>Set when the analysis could not run.</summary>
    public string Error { get; set; }
}
