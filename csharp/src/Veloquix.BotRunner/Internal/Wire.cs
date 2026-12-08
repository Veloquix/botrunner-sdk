using System;
using System.Collections.Generic;
using Veloquix.BotRunner.Actions;
using Veloquix.BotRunner.Events;

namespace Veloquix.BotRunner.Internal;

/// <summary>A variable as BotRunner sends and receives it.</summary>
internal sealed class WireVariable
{
    public string Value { get; set; }
    public bool IsSensitive { get; set; }
    public bool AvailableToAgent { get; set; }

    public WireVariable Copy() => new() { Value = Value, IsSensitive = IsSensitive, AvailableToAgent = AvailableToAgent };

    public bool SameAs(WireVariable other)
        => Value == other.Value && IsSensitive == other.IsSensitive && AvailableToAgent == other.AvailableToAgent;
}

/// <summary>The body of a webhook call from BotRunner.</summary>
internal sealed class WebhookRequest
{
    public Guid ConversationId { get; set; }
    public Guid ConnectionId { get; set; }
    public Channels CurrentChannels { get; set; }
    public Connection PrimaryConnection { get; set; }
    public Connection SecondaryConnection { get; set; }
    public Dictionary<string, WireVariable> Variables { get; set; }
    public List<TranscriptLine> Transcript { get; set; }
    public bool IsActive { get; set; }
    public List<string> Tags { get; set; }
    public string LastAction { get; set; }
    public BotEvent State { get; set; }
    public string BotRunnerUrl { get; set; }
    public List<string> SecretNames { get; set; }
    public string SecretKey { get; set; }
    public List<string> Files { get; set; }
    public CustomerHistory CustomerHistory { get; set; }
}

/// <summary>The body the bot answers a webhook call with.</summary>
internal sealed class WebhookResponse
{
    public Guid ConversationId { get; set; }
    public List<BotAction> Actions { get; set; } = [];
    public List<object> DataUpdates { get; set; } = [];
}

internal sealed class SetVariables
{
    public string Type => nameof(SetVariables);
    public Dictionary<string, WireVariable> Variables { get; set; }
}

internal sealed class RemoveVariables
{
    public string Type => nameof(RemoveVariables);
    public List<string> Names { get; set; }
}

internal sealed class AddTags
{
    public string Type => nameof(AddTags);
    public List<string> Tags { get; set; }
}

internal sealed class RemoveTags
{
    public string Type => nameof(RemoveTags);
    public List<string> Tags { get; set; }
}

internal sealed class SecretsRequest
{
    public List<string> Names { get; set; }
}

internal sealed class SecretsResponse
{
    public Dictionary<string, string> Secrets { get; set; }
}
