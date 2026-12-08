using System;
using System.Text.Json;
using System.Text.Json.Serialization;

namespace Veloquix.BotRunner.Events;

/// <summary>
/// Something that happened in the conversation: the reason BotRunner is calling your bot.
/// Switch on the concrete type to decide what to do next.
/// </summary>
public abstract class BotEvent
{
    /// <summary>BotRunner's name for the event, e.g. <c>CallReceived</c>.</summary>
    [JsonInclude]
    public string Type { get; internal set; }

    /// <summary>The connection the event happened on; empty when it is not tied to one.</summary>
    public Guid ConnectionId { get; set; }

    /// <summary>The channel the event happened on, when it is tied to one.</summary>
    public ChannelType? Channel { get; set; }
}

/// <summary>An event this version of the SDK does not know. Upgrade the SDK to handle it by type.</summary>
public sealed class UnknownEvent : BotEvent
{
    /// <summary>The event exactly as BotRunner sent it.</summary>
    [JsonIgnore]
    public JsonElement Raw { get; internal set; }
}
