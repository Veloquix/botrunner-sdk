using System;
using System.Collections.Generic;

namespace Veloquix.BotRunner.Events;

/// <summary>Who picked up a call the bot placed.</summary>
public enum Answerer
{
    Unknown,
    Human,
    Machine,
    /// <summary>Detection ran and could not decide.</summary>
    Unsure,
    /// <summary>The dial asked for no answering-machine detection.</summary>
    NotChecked
}

/// <summary>Why a call the bot placed did not connect.</summary>
public enum MissedReason
{
    Unknown,
    NoAnswer,
    /// <summary>The other side declined the call or the line was busy.</summary>
    Busy,
    /// <summary>Nobody with the requested skill is reachable right now.</summary>
    Unavailable,
    Cancelled,
    /// <summary>The requested skill is outside its opening hours.</summary>
    Closed,
    /// <summary>The requested skill does not exist on the account.</summary>
    MissingSkill
}

/// <summary>How a ConnectCall went.</summary>
public enum ConnectCallOutcome
{
    /// <summary>An outcome this version of the SDK does not know. BotRunner never sends it.</summary>
    Unknown,
    /// <summary>The caller and whoever answered are talking. Either of them hanging up ends the conversation.</summary>
    Connected,
    /// <summary>It rang out.</summary>
    NoAnswer,
    /// <summary>The call was declined, or the line was busy.</summary>
    Refused,
    /// <summary>
    /// Nobody could be rung: no agent holding the skill is reachable, the number is not one the
    /// account may call, or someone is already being rung or is on the call.
    /// </summary>
    Unavailable,
    /// <summary>The skill is outside its opening hours. Nobody was rung.</summary>
    Closed,
    /// <summary>The account has no such skill or location, or the request named nothing to ring.</summary>
    NotFound,
    /// <summary>The caller's call ended before anyone was joined to it.</summary>
    CallerHungUp
}

/// <summary>A phone call arrived. Usually the first event of a conversation.</summary>
public sealed class CallReceived : BotEvent
{
    /// <summary>True when the call looks like spam or an autodialer.</summary>
    public bool MayBeJunk { get; set; }
    public Dictionary<string, string> SIPHeaders { get; set; } = [];
    /// <summary>Set when another bot handed this caller over.</summary>
    public BotTransferOrigin TransferredFrom { get; set; }
}

/// <summary>Where a transferred caller came from.</summary>
public sealed class BotTransferOrigin
{
    public Guid ApplicationId { get; set; }
    public Guid ConversationId { get; set; }
    /// <summary>The handing-off bot's reason, in its words.</summary>
    public string Reason { get; set; }
    public string CallerName { get; set; }
}

/// <summary>A call the bot placed to the user was answered; the phone channel is live.</summary>
public sealed class OutboundCallStarted : BotEvent
{
    public Answerer Answerer { get; set; }
}

/// <summary>A text message arrived that is not the answer to an open question.</summary>
public sealed class SMSReceived : BotEvent
{
    public string Text { get; set; }
}

/// <summary>
/// The person wrote on a channel the bot was not asking anything on. The channel is now part of the
/// conversation, so the bot can reply there.
/// </summary>
public sealed class MessageReceived : BotEvent
{
    public string Text { get; set; }
}

/// <summary>Everything you sent has finished and nothing is waiting on the person.</summary>
public sealed class Ready : BotEvent;

/// <summary>
/// A live phone call has nothing left to do. Reply with actions and the call continues; reply with none
/// and BotRunner apologizes to the caller and hangs up.
/// </summary>
public sealed class Stalled : BotEvent
{
    public int IdleForSeconds { get; set; }
    public int MaxIdleSeconds { get; set; }
}

/// <summary>No audio was heard in the first seconds of the call; possibly an autodialer.</summary>
public sealed class NoAudioDetected : BotEvent;

/// <summary>
/// BotRunner hit a failure and the conversation is about to end. Reply with a goodbye to have it played
/// first; reply with nothing and the caller hears a stock apology.
/// </summary>
public sealed class SystemFailure : BotEvent
{
    public string Message { get; set; }
}

/// <summary>One channel of the conversation closed; others may still be open.</summary>
public sealed class ChannelClosed : BotEvent;

/// <summary>The conversation was brought to a close. Nothing more can be sent.</summary>
public sealed class ConversationEnded : BotEvent
{
    /// <summary>True when the person ended it (hung up, closed the chat).</summary>
    public bool ByUser { get; set; }
    /// <summary>When the conversation is parked: until this time the same person can resume it.</summary>
    public DateTimeOffset? ParkedUntil { get; set; }
    /// <summary>Set when it ended because the caller was handed to this other bot.</summary>
    public Guid? TransferredTo { get; set; }
}

/// <summary>The person went quiet for too long and BotRunner closed the conversation.</summary>
public sealed class ConversationAbandoned : BotEvent
{
    public DateTimeOffset LastInteraction { get; set; }
    public int IdleForSeconds { get; set; }
}

/// <summary>
/// A parked conversation is live again: the same person got back in touch. Variables, tags and the
/// transcript are intact. Nothing is asked yet, so respond as you would to a new call or message.
/// </summary>
public sealed class ConversationResumed : BotEvent
{
    /// <summary>What they sent; empty for a call.</summary>
    public string Text { get; set; }
    public DateTimeOffset EndedAt { get; set; }
    public int ParkedForSeconds { get; set; }
}

/// <summary>
/// Web chat: the person's browser has been gone for a while. The conversation is still running; reply
/// with nothing to wait for them, or end it.
/// </summary>
public sealed class UserDisconnected : BotEvent
{
    public DateTimeOffset DisconnectedAt { get; set; }
    public int DisconnectedForSeconds { get; set; }
}

/// <summary>Web chat: the person came back after a <see cref="UserDisconnected"/>.</summary>
public sealed class UserReconnected : BotEvent
{
    public DateTimeOffset DisconnectedAt { get; set; }
    public DateTimeOffset ReconnectedAt { get; set; }
    public int DisconnectedForSeconds { get; set; }
}

/// <summary>A voicemail finished recording while the caller was still on the line.</summary>
public sealed class MessageRecorded : BotEvent
{
    public Guid VoicemailId { get; set; }
    public int Seconds { get; set; }
    /// <summary>What was said, as best it could be read; may be empty.</summary>
    public string Transcript { get; set; }
}

/// <summary>A call the bot placed did not connect. The original caller is still with the bot.</summary>
public sealed class ConnectionMissed : BotEvent
{
    public MissedReason Reason { get; set; }
}

/// <summary>A second party the bot dialed has answered. Bridge them with a Connect action.</summary>
public sealed class ConnectionMade : BotEvent
{
    public Answerer Answerer { get; set; }
}

/// <summary>One side of the conversation hung up while the conversation was kept alive.</summary>
public sealed class ConnectionClosed : BotEvent;

/// <summary>The two connections are now bridged and can hear each other.</summary>
public sealed class ConnectionsJoined : BotEvent;

/// <summary>
/// How a ConnectCall went. It is the only event the request produces, and it arrives once BotRunner
/// has nothing left to do for it. <see cref="BotEvent.ConnectionId"/> is the connection of whoever
/// answered when the outcome is Connected, and empty otherwise.
/// </summary>
public sealed class ConnectCallFinished : BotEvent
{
    public ConnectCallOutcome Outcome { get; set; }
}

/// <summary>
/// The caller is on their way to another bot. Nothing more can be said on this call; a
/// <see cref="ConversationEnded"/> follows.
/// </summary>
public sealed class TransferStarted : BotEvent
{
    public Guid ApplicationId { get; set; }
    public bool Bridged { get; set; }
}

/// <summary>A background listener heard one of its triggers.</summary>
public sealed class ListenerTriggered : BotEvent
{
    public string ListenerName { get; set; }
    public string TriggerName { get; set; }
    /// <summary>The keyword that matched, for a keyword trigger.</summary>
    public string Keyword { get; set; }
    /// <summary>The key pressed, for a keypad trigger.</summary>
    public string Key { get; set; }
    /// <summary>What the person said around the trigger.</summary>
    public string Text { get; set; }
    /// <summary>True when the step that was running was cut short for this.</summary>
    public bool InterruptedStep { get; set; }
}

/// <summary>A background listener stopped on its own.</summary>
public sealed class ListenerStopped : BotEvent
{
    public string ListenerName { get; set; }
    public string Reason { get; set; }
    public bool Failed { get; set; }
}

/// <summary>One utterance relayed through live translation; sent only when you asked for them.</summary>
public sealed class UtteranceTranslated : BotEvent
{
    public string SourceLanguage { get; set; }
    public string TargetLanguage { get; set; }
    public string Text { get; set; }
    public string Translation { get; set; }
}

/// <summary>
/// Live translation stopped for the person on this connection. Both people still hear each other's
/// own voice.
/// </summary>
public sealed class TranslationStopped : BotEvent
{
    public string Reason { get; set; }
}
