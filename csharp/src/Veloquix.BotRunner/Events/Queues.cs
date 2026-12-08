using System;

namespace Veloquix.BotRunner.Events;

/// <summary>Why a callback could not be scheduled.</summary>
public enum QueueCallbackRefusal
{
    Unknown,
    /// <summary>The conversation is not waiting in a queue, or agents are ringing right now.</summary>
    NotWaiting,
    /// <summary>The queue is not offering callbacks at the moment.</summary>
    NotOffered,
    /// <summary>The number is not usable.</summary>
    InvalidNumber,
    QueueUnavailable
}

/// <summary>Why a wait in a queue ended without an agent.</summary>
public enum QueueLeftReason
{
    Unknown,
    /// <summary>You asked to leave.</summary>
    Left,
    /// <summary>The queue's maximum wait passed.</summary>
    MaxWait,
    /// <summary>Nobody who serves the queue is on shift.</summary>
    NoAgents,
    /// <summary>The queue does not exist or is closed.</summary>
    QueueClosed,
    QueueUnavailable,
    /// <summary>Another reason; see the event's detail.</summary>
    Ended,
    /// <summary>The queue is full, so the caller never got in.</summary>
    QueueFull
}

/// <summary>The caller is waiting in the queue. Start the hold audio.</summary>
public sealed class QueueEntered : BotEvent
{
    public Guid QueueId { get; set; }
    public Guid EntryId { get; set; }
    /// <summary>Place in line, starting at 1.</summary>
    public int Position { get; set; }
    /// <summary>Rounded up to the minute; 1200 means "more than 20 minutes".</summary>
    public int EstimatedWaitSeconds { get; set; }
    /// <summary>Nobody who serves the queue is on shift right now.</summary>
    public bool NoAgents { get; set; }
    /// <summary>The queue would rather call this person back; offer it with a RequestCallback action.</summary>
    public bool CallbackOffered { get; set; }
}

/// <summary>Where the caller stands in the queue now.</summary>
public sealed class QueueUpdate : BotEvent
{
    public Guid QueueId { get; set; }
    public int Position { get; set; }
    public int EstimatedWaitSeconds { get; set; }
    public bool NoAgents { get; set; }
    public bool CallbackOffered { get; set; }
}

/// <summary>
/// The person will be called back and keeps their place in line. Unless <see cref="OfferedByBotRunner"/>
/// is set, say goodbye and end the call.
/// </summary>
public sealed class QueueCallbackScheduled : BotEvent
{
    public Guid QueueId { get; set; }
    public Guid EntryId { get; set; }
    /// <summary>The number that will be rung.</summary>
    public string Number { get; set; }
    public int Position { get; set; }
    public int EstimatedWaitSeconds { get; set; }
    /// <summary>True when BotRunner made the offer itself and is already saying goodbye; send no actions.</summary>
    public bool OfferedByBotRunner { get; set; }
}

/// <summary>The callback was not scheduled; the caller is still holding.</summary>
public sealed class QueueCallbackRefused : BotEvent
{
    public Guid QueueId { get; set; }
    public QueueCallbackRefusal Reason { get; set; }
    public string Detail { get; set; }
}

/// <summary>
/// The person answered their callback and the conversation is live again. An agent is being found;
/// <see cref="QueueConnected"/> or <see cref="QueueLeft"/> follows.
/// </summary>
public sealed class QueueCallbackAnswered : BotEvent
{
    public Guid QueueId { get; set; }
    public Guid EntryId { get; set; }
    /// <summary>Which callback attempt reached them, starting at 1.</summary>
    public int Attempt { get; set; }
}

/// <summary>An agent answered and is talking to the caller.</summary>
public sealed class QueueConnected : BotEvent
{
    public Guid QueueId { get; set; }
    public Guid AgentId { get; set; }
}

/// <summary>The wait ended without an agent. The caller is still on the line.</summary>
public sealed class QueueLeft : BotEvent
{
    public Guid QueueId { get; set; }
    public QueueLeftReason Reason { get; set; }
    public string Detail { get; set; }
}
