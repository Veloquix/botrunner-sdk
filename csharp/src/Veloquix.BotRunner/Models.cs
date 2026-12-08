using System;
using System.Collections.Generic;

namespace Veloquix.BotRunner;

/// <summary>One party in the conversation: the person who reached the bot, or someone the bot dialed.</summary>
public sealed class Connection
{
    public Guid Id { get; set; }
    public Channels Channels { get; set; } = new();
}

/// <summary>The channels open on a connection; a channel that is not open is null.</summary>
public sealed class Channels
{
    public PhoneChannel Phone { get; set; }
    public SmsChannel Sms { get; set; }
    public ChatChannel Chat { get; set; }
}

/// <summary>A phone call between the person and the bot.</summary>
public sealed class PhoneChannel
{
    public string UserNumber { get; set; }
    public string BotNumber { get; set; }
    /// <summary>True when the bot placed the call.</summary>
    public bool IsOutbound { get; set; }
    public bool MayBeJunk { get; set; }
    public DateTimeOffset ChannelStarted { get; set; }
    public DateTimeOffset? ChannelEnded { get; set; }
}

/// <summary>A text message thread between the person and the bot.</summary>
public sealed class SmsChannel
{
    public string UserNumber { get; set; }
    public string BotNumber { get; set; }
    public bool IsOutbound { get; set; }
    public DateTimeOffset ChannelStarted { get; set; }
    public DateTimeOffset? ChannelEnded { get; set; }
}

/// <summary>A web chat between the person and the bot.</summary>
public sealed class ChatChannel
{
    /// <summary>The site the chat was opened from.</summary>
    public string Origin { get; set; }
    public DateTimeOffset ChannelStarted { get; set; }
    public DateTimeOffset? ChannelEnded { get; set; }
}

/// <summary>One line of what has been said in the conversation.</summary>
public sealed class TranscriptLine
{
    public Guid ConnectionId { get; set; }
    public ChannelType ChannelType { get; set; }
    /// <summary>The name of the action that produced the line.</summary>
    public string Action { get; set; }
    public string LanguageCode { get; set; }
    public string Text { get; set; }
    /// <summary>How BotRunner interpreted the line, when it did.</summary>
    public string ParseInfo { get; set; }
    public Speaker Speaker { get; set; }
    public DateTimeOffset Timestamp { get; set; }
    /// <summary>The LLM chat the line belongs to, if any.</summary>
    public string Chat { get; set; }
}

/// <summary>
/// What is known about the person from earlier conversations. Only present when the application
/// remembers conversations.
/// </summary>
public sealed class CustomerHistory
{
    /// <summary>The customer on file, or null when the contact is new.</summary>
    public KnownCustomer Customer { get; set; }
    /// <summary>Their most recent remembered conversations, newest first.</summary>
    public List<PastConversation> Conversations { get; set; } = [];
}

/// <summary>A customer the account has on file.</summary>
public sealed class KnownCustomer
{
    public long Id { get; set; }
    public string Name { get; set; }
    /// <summary>Your own identifier for this person, when you set one.</summary>
    public string CustomIdentifier { get; set; }
    public string PhoneNumber { get; set; }
    public string Email { get; set; }
    public bool TextingAllowed { get; set; }
}

/// <summary>An earlier conversation with the same person.</summary>
public sealed class PastConversation
{
    public Guid ConversationId { get; set; }
    /// <summary>Which of the account's bots ran it.</summary>
    public Guid ApplicationId { get; set; }
    public List<string> Channels { get; set; } = [];
    public DateTimeOffset Started { get; set; }
    public DateTimeOffset? Ended { get; set; }
    /// <summary>A summary of what was said, with sensitive values left out.</summary>
    public string Summary { get; set; }
    /// <summary>The notes your bot stored in <see cref="Conversation.CustomerHistoryDetails"/> that time.</summary>
    public string ClientDetails { get; set; }
}

/// <summary>A file attached to the application.</summary>
public sealed class BotFile
{
    public string Path { get; init; }
    public string ContentType { get; init; }
    public byte[] Content { get; init; }

    /// <summary>The content decoded as UTF-8 text.</summary>
    public string AsText() => System.Text.Encoding.UTF8.GetString(Content);
}
