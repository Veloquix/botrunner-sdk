using System;
using System.Collections.Generic;
using System.Text.Json.Serialization;

namespace Veloquix.BotRunner.Events;

/// <summary>Why an answer could not be used.</summary>
public enum InvalidReason
{
    Unknown,
    /// <summary>Something was heard, but it could not be recognized as speech.</summary>
    Noise,
    /// <summary>The person did not answer in time.</summary>
    Silence,
    /// <summary>The answer did not match anything the question accepts.</summary>
    NoMatch
}

/// <summary>A rule an otherwise usable answer broke.</summary>
public enum ValidationFailure
{
    Unknown,
    BelowMinLength,
    AboveMaxLength,
    FailedRegex,
    NoDecimalsAllowed,
    WrongIntent,
    LowConfidence
}

/// <summary>The person answered a question. The concrete type says how the answer was read.</summary>
public abstract class Answer : BotEvent
{
    /// <summary>The name of the question this answers.</summary>
    public string QuestionName { get; set; }
    /// <summary>What the person said or typed, before interpretation.</summary>
    public string RawText { get; set; }
    /// <summary>Rules the answer broke; empty when it is fully valid.</summary>
    public List<ValidationFailure> ValidationFailures { get; set; } = [];
    /// <summary>True when the answer was keyed on the phone keypad rather than spoken.</summary>
    [JsonPropertyName("usedDTMF")]
    public bool UsedKeypad { get; set; }
    public DateTimeOffset Timestamp { get; set; }
}

/// <summary>A number was given.</summary>
public sealed class NumericAnswerReceived : Answer
{
    public decimal Value { get; set; }
}

/// <summary>Free text was given.</summary>
public sealed class StringAnswerReceived : Answer
{
    public string Value { get; set; }
}

/// <summary>A yes or a no was given.</summary>
public sealed class YesNoAnswerReceived : Answer
{
    public bool Value { get; set; }
}

/// <summary>A menu option was chosen, by key or by saying one of its keywords.</summary>
public sealed class DtmfAnswerReceived : Answer
{
    public string Key { get; set; }
}

/// <summary>The answer as interpreted by natural-language understanding.</summary>
public sealed class NlpAnswerReceived : Answer
{
    /// <summary>Notes on how the answer was read.</summary>
    public string Judgment { get; set; }
    /// <summary>The reply to the instructions you gave.</summary>
    [JsonPropertyName("answer")]
    public string Reply { get; set; }
    /// <summary>One of the intents you offered, or "none".</summary>
    public string Intent { get; set; }
    /// <summary>Extracted values by entity name; nested values are JSON text.</summary>
    public Dictionary<string, string> Entities { get; set; } = [];
    public NlpConfidence Confidence { get; set; }
}

/// <summary>Self-reported confidence; each member is "complete", "high", "medium", or "not".</summary>
public sealed class NlpConfidence
{
    public string Intent { get; set; }
    public string Entities { get; set; }
    public string Answer { get; set; }
}

/// <summary>The person asked for a moment before answering.</summary>
public sealed class UserNeedsTime : Answer;

/// <summary>The person is back after asking for a moment.</summary>
public sealed class UserIsReady : Answer;

/// <summary>The person asked for help with the question.</summary>
public sealed class UserWantsHelp : Answer;

/// <summary>The person said they do not know the answer.</summary>
public sealed class UserDoesntKnow : Answer;

/// <summary>The question got no usable answer; see <see cref="Reason"/>.</summary>
public sealed class InvalidAnswerReceived : BotEvent
{
    public string QuestionName { get; set; }
    public string RawText { get; set; }
    [JsonPropertyName("invalidType")]
    public InvalidReason Reason { get; set; }
    public DateTimeOffset Timestamp { get; set; }
}
