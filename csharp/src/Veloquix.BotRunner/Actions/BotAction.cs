using System;
using System.Text.Json.Serialization;
using Veloquix.BotRunner.Internal;

namespace Veloquix.BotRunner.Actions;

/// <summary>
/// One thing for BotRunner to do. Actions run in the order you add them. Every action has a name;
/// it comes back as <see cref="Conversation.LastAction"/> so you know where the conversation is.
/// </summary>
[JsonPolymorphic(TypeDiscriminatorPropertyName = "type")]
[JsonDerivedType(typeof(Talk), "Talk")]
[JsonDerivedType(typeof(AskQuestion), "AskQuestion")]
[JsonDerivedType(typeof(AskAudio), "Ask")]
[JsonDerivedType(typeof(PlayAudio), "PlayAudio")]
[JsonDerivedType(typeof(SendDTMF), "SendDTMF")]
[JsonDerivedType(typeof(SendSMS), "SendSMS")]
[JsonDerivedType(typeof(ClearAudio), "ClearAudio")]
[JsonDerivedType(typeof(CloseChannel), "CloseChannel")]
[JsonDerivedType(typeof(EndConversation), "EndConversation")]
[JsonDerivedType(typeof(RecordMessage), "RecordMessage")]
[JsonDerivedType(typeof(NLPAnalysis), "NLPAnalysis")]
[JsonDerivedType(typeof(LLMChat), "LLMHandling")]
[JsonDerivedType(typeof(LLMOnePass), "LLMOnePass")]
[JsonDerivedType(typeof(LLMToolResults), "LLMToolResults")]
[JsonDerivedType(typeof(BackgroundListener), "BackgroundListener")]
[JsonDerivedType(typeof(StopListener), "StopListener")]
[JsonDerivedType(typeof(DialConnection), "DialConnection")]
[JsonDerivedType(typeof(DialSkill), "DialSkill")]
[JsonDerivedType(typeof(ConnectCall), "ConnectCall")]
[JsonDerivedType(typeof(OutboundDial), "OutboundDial")]
[JsonDerivedType(typeof(Connect), "Connect")]
[JsonDerivedType(typeof(CloseConnection), "CloseConnection")]
[JsonDerivedType(typeof(TransferToBot), "TransferToBot")]
[JsonDerivedType(typeof(EnterQueue), "EnterQueue")]
[JsonDerivedType(typeof(LeaveQueue), "LeaveQueue")]
[JsonDerivedType(typeof(RequestCallback), "RequestCallback")]
public abstract class BotAction
{
    public string Name { get; set; }
}

/// <summary>An action aimed at one connection. Leave the id empty for the primary connection.</summary>
public abstract class ConnectionAction : BotAction
{
    public Guid ConnectionId { get; set; }
}

/// <summary>Says something to the person: spoken on a call, sent as a message elsewhere.</summary>
public sealed class Talk : ConnectionAction
{
    /// <summary>The text shown in chat and recorded in the transcript.</summary>
    public string Message { get; set; }
    /// <summary>Optional phone-only wording, for pronunciation hints or SSML.</summary>
    public string SpokenMessage { get; set; }
    [JsonPropertyName("usesSSML")]
    public bool UsesSSML { get; set; }
    /// <summary>Defaults to the conversation's language.</summary>
    public string LanguageCode { get; set; }
    /// <summary>Defaults to the channel the conversation is happening on.</summary>
    public ChannelType ChannelType { get; set; }
    /// <summary>A specific speech voice; leave null for the default.</summary>
    public string Voice { get; set; }
    /// <summary>Whether the message is kept in the transcript.</summary>
    [JsonPropertyName("canRecord")]
    public bool Record { get; set; } = true;
}

/// <summary>Plays audio on a call: raw 16-bit, 8 kHz, mono PCM.</summary>
public sealed class PlayAudio : ConnectionAction
{
    [JsonPropertyName("audioAsBase64")]
    public byte[] Audio { get; set; }
    [JsonInclude]
    internal string Format { get; set; } = WellKnown.AudioFormat;
    /// <summary>How many extra times to play it after the first.</summary>
    public int RepeatCount { get; set; }
    public ChannelType ChannelType { get; set; } = ChannelType.Phone;
}

/// <summary>Presses phone keys on the call, in order: 0-9, *, #, A-D.</summary>
public sealed class SendDTMF : ConnectionAction
{
    public string Keys { get; set; }
}

/// <summary>Sends a one-off text message that expects no reply.</summary>
public sealed class SendSMS : BotAction
{
    /// <summary>Leave null to text the person the bot is talking to.</summary>
    public string ToNumber { get; set; }
    public string Message { get; set; }
}

/// <summary>Stops everything playing or pending on the connection, including an open question.</summary>
public sealed class ClearAudio : ConnectionAction;

/// <summary>Closes one channel of a connection and leaves the others open.</summary>
public sealed class CloseChannel : ConnectionAction
{
    public ChannelType Channel { get; set; }
}

/// <summary>Ends the conversation. Nothing added after it will run.</summary>
public sealed class EndConversation : ConnectionAction;

/// <summary>
/// Takes a voicemail: beeps, then records until the caller hangs up, goes quiet, presses a key or runs
/// out of time. Say your own "leave a message" prompt first.
/// </summary>
public sealed class RecordMessage : ConnectionAction
{
    /// <summary>The skill whose team receives the message; null leaves it for the whole account.</summary>
    public Guid? SkillId { get; set; }
    public int MaxSeconds { get; set; } = 120;
    /// <summary>The language the caller is expected to speak.</summary>
    public string LanguageCode { get; set; }
}
