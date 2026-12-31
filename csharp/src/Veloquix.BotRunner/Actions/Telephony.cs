using System;
using System.Collections.Generic;
using System.Linq;
using System.Text.Json.Serialization;

namespace Veloquix.BotRunner.Actions;

/// <summary>
/// Listens in the background on a call while other things happen, and sends a ListenerTriggered event
/// when a trigger matches. A listener lives until stopped, until it fires with
/// <see cref="StopOnTrigger"/> set, or until the connection ends.
/// </summary>
public sealed class BackgroundListener : ConnectionAction
{
    /// <summary>The language of the speech to recognize; defaults to the conversation's language.</summary>
    public string LanguageCode { get; set; }
    public List<Trigger> Triggers { get; set; } = [];
    [JsonPropertyName("stopListeningOnTrigger")]
    public bool StopOnTrigger { get; set; }
    /// <summary>Cut short whatever is running on the connection when a trigger fires.</summary>
    public bool InterruptCurrentStep { get; set; } = true;
}

/// <summary>Stops one background listener by name, or all of them when no name is given.</summary>
public sealed class StopListener : ConnectionAction
{
    public string ListenerName { get; set; } = string.Empty;
}

/// <summary>What a background listener waits for.</summary>
[JsonPolymorphic(TypeDiscriminatorPropertyName = "type")]
[JsonDerivedType(typeof(KeywordTrigger), "KeywordTrigger")]
[JsonDerivedType(typeof(KeyTrigger), "DTMFTrigger")]
public abstract class Trigger
{
    public string Name { get; set; }
}

/// <summary>Fires when any of the keywords is heard as a whole word or phrase.</summary>
public sealed class KeywordTrigger : Trigger
{
    public KeywordTrigger() { }

    public KeywordTrigger(string name, params string[] keywords)
    {
        Name = name;
        Keywords = keywords.ToList();
    }

    public List<string> Keywords { get; set; } = [];
}

/// <summary>Fires when the person presses the phone key.</summary>
public sealed class KeyTrigger : Trigger
{
    public KeyTrigger() { }

    public KeyTrigger(string name, string key)
    {
        Name = name;
        Key = key;
    }

    public string Key { get; set; }
}

/// <summary>
/// Calls a second party while the original caller stays with the bot. A ConnectionMade or
/// ConnectionMissed event follows; bridge the two with <see cref="Connect"/>.
/// </summary>
public sealed class DialConnection : BotAction
{
    /// <summary>The number to call.</summary>
    public string To { get; set; }
    /// <summary>Show the original caller's number as the caller ID instead of the bot's.</summary>
    [JsonPropertyName("asOtherConnection")]
    public bool PresentCallerNumber { get; set; }
    /// <summary>How long to ring; keep it short enough to stay out of voicemail.</summary>
    [JsonPropertyName("timeout")]
    public int TimeoutSeconds { get; set; } = 30;
    /// <summary>Check whether a person or a machine answered before reporting the call as made.</summary>
    [JsonPropertyName("useAMD")]
    public bool DetectAnsweringMachine { get; set; } = true;
}

/// <summary>
/// Rings every available agent holding a skill and takes the first to answer. Name the skill by id or
/// by name. A ConnectionMade or ConnectionMissed event follows, or the queue events when
/// <see cref="UseQueue"/> is set and the skill has a queue.
/// </summary>
public sealed class DialSkill : BotAction
{
    [JsonPropertyName("skillIdentifier")]
    public Guid SkillId { get; set; }
    /// <summary>The skill's name, matched without regard to case. Ignored when the id is set.</summary>
    public string SkillName { get; set; }
    [JsonPropertyName("timeout")]
    public int TimeoutSeconds { get; set; } = 30;
    /// <summary>Show the original caller's number to the agent instead of the bot's.</summary>
    [JsonPropertyName("asOtherConnection")]
    public bool PresentCallerNumber { get; set; } = true;
    /// <summary>Have the caller wait in the skill's queue when it has one.</summary>
    public bool UseQueue { get; set; }
}

/// <summary>
/// Puts the caller through to someone in one request. BotRunner rings them, plays the caller a ring
/// while it does, joins the two when someone answers, and sends a single ConnectCallFinished event
/// saying how it went. No Ready, ConnectionMade or ConnectionsJoined event arrives while it runs, and
/// once the two are joined either of them hanging up ends the conversation. Ring a skill by name or
/// id, or one destination with <see cref="To"/>.
/// </summary>
public sealed class ConnectCall : BotAction
{
    /// <summary>The skill to ring, matched without regard to case. Ignored when the id is set.</summary>
    public string SkillName { get; set; }
    [JsonPropertyName("skillIdentifier")]
    public Guid SkillId { get; set; }
    /// <summary>
    /// One destination, when no skill is named: an agent (<see cref="Agent"/>), one of the account's
    /// locations (<see cref="Location"/>), or a phone number. An agent sees the caller's number; a
    /// location or a number sees the number the caller dialed.
    /// </summary>
    public string To { get; set; }
    /// <summary>How long to ring. An agent's app can take 15 seconds to wake before it rings.</summary>
    [JsonPropertyName("timeout")]
    public int TimeoutSeconds { get; set; } = 30;
    /// <summary>
    /// What to say to whoever answers after the caller has hung up. Left unset, a caller hanging up
    /// stops the ring. Set, the ring carries on: whoever answers hears this and is hung up on, and
    /// only then does ConnectCallFinished arrive, as CallerHungUp.
    /// </summary>
    public string PoliteHangup { get; set; }

    /// <summary>The <see cref="To"/> that rings one agent's app, whatever their presence says.</summary>
    public static string Agent(Guid agentId) => $"agent/{agentId}";

    /// <summary>The <see cref="To"/> that calls one of the account's locations at its verified number.</summary>
    public static string Location(Guid locationId) => $"location/{locationId}";
}

/// <summary>
/// Calls the person the bot is already talking to on another channel, such as from a web chat. An
/// OutboundCallStarted or ConnectionMissed event follows. Outbound calling must be enabled for the
/// application.
/// </summary>
public sealed class OutboundDial : ConnectionAction
{
    /// <summary>The number to call, in E.164 form.</summary>
    public string To { get; set; }
    /// <summary>The caller ID: one of the bot's own voice numbers, in E.164 form.</summary>
    public string From { get; set; }
    [JsonPropertyName("timeout")]
    public int TimeoutSeconds { get; set; } = 30;
    [JsonPropertyName("useAMD")]
    public bool DetectAnsweringMachine { get; set; } = true;
}

/// <summary>Bridges the conversation's two connections so the people on them can talk.</summary>
public sealed class Connect : BotAction
{
    /// <summary>A plain transfer by default; use <see cref="TranslationStrategy"/> for live translation.</summary>
    [JsonPropertyName("conversationStrategy")]
    public ConversationStrategy Strategy { get; set; } = new TransferStrategy();
    [JsonPropertyName("strategy")]
    public CloseStrategy OnHangup { get; set; } = CloseStrategy.EndOnHangup;
}

/// <summary>How two bridged connections talk to each other.</summary>
[JsonPolymorphic(TypeDiscriminatorPropertyName = "type")]
[JsonDerivedType(typeof(TransferStrategy), "TransferConversationStrategy")]
[JsonDerivedType(typeof(TranslationStrategy), "TranslationConversationStrategy")]
public abstract class ConversationStrategy;

/// <summary>The two people hear each other directly.</summary>
public sealed class TransferStrategy : ConversationStrategy;

/// <summary>
/// Each person hears the other translated into their own language, with the original voice kept
/// quietly underneath. Phone calls only.
/// </summary>
public sealed class TranslationStrategy : ConversationStrategy
{
    /// <summary>The caller's language; defaults to the conversation's language.</summary>
    public string UserLanguage { get; set; }
    /// <summary>The agent's language. Required.</summary>
    public string AgentLanguage { get; set; }
    /// <summary>The voice that speaks to the caller; defaults by language.</summary>
    public string UserVoice { get; set; }
    /// <summary>The voice that speaks to the agent; defaults by language.</summary>
    public string AgentVoice { get; set; }
    /// <summary>How loud the original voice is under the translation, from 0 (muted) to 1.</summary>
    public double OriginalVoiceLevel { get; set; } = 0.2;
    /// <summary>Also send an UtteranceTranslated event for every relayed utterance.</summary>
    public bool ReportUtterances { get; set; }
    /// <summary>Translate once this many words have been heard instead of waiting for a pause; zero waits.</summary>
    public int MaxWordsPerBatch { get; set; } = 14;
    /// <summary>Set when the call may involve sensitive information.</summary>
    public bool Sensitive { get; set; }
}

/// <summary>Hangs up one connection and keeps the conversation going on the other.</summary>
public sealed class CloseConnection : ConnectionAction;

/// <summary>
/// Hands the caller to another of your bots and ends this bot's part in the call. A TransferStarted
/// event follows, or ConnectionMissed when the other bot could not be reached. Phone calls only.
/// </summary>
public sealed class TransferToBot : BotAction
{
    /// <summary>The application id of the bot to hand the caller to.</summary>
    public Guid ApplicationId { get; set; }
    /// <summary>Why, in a few words; the other bot sees it.</summary>
    public string Reason { get; set; }
    [JsonPropertyName("timeout")]
    public int TimeoutSeconds { get; set; } = 20;
}

/// <summary>
/// Puts the caller in a call queue and holds them there. QueueEntered follows straight away, QueueUpdate
/// on your cadence, then QueueConnected when an agent answers or QueueLeft when the wait ends without
/// one. Play hold audio or say something on each update.
/// </summary>
public sealed class EnterQueue : BotAction
{
    public Guid QueueId { get; set; }
    /// <summary>Seconds between QueueUpdate events; zero for none.</summary>
    public int UpdateEverySeconds { get; set; } = 60;
    /// <summary>Leave the queue once nobody has been on shift to serve it for this many seconds.</summary>
    public int GiveUpWhenNobodyOnShiftSeconds { get; set; } = 60;
    /// <summary>What happens when one side hangs up after the agent is connected.</summary>
    public CloseStrategy CloseStrategy { get; set; } = CloseStrategy.EndOnHangup;
    /// <summary>
    /// Let BotRunner offer the caller a callback itself when the queue has one to offer, and handle the
    /// whole exchange. You then only hear about it through a QueueCallbackScheduled event.
    /// </summary>
    public bool OfferCallback { get; set; }
    /// <summary>Rewords BotRunner's callback offer; only used with <see cref="OfferCallback"/>.</summary>
    public CallbackPrompts CallbackPrompts { get; set; }
}

/// <summary>
/// The wording of BotRunner's own callback offer. Null members keep the defaults. <c>{minutes}</c> is
/// replaced with the estimated wait and <c>{number}</c> with the callback number.
/// </summary>
public sealed class CallbackPrompts
{
    /// <summary>Asks whether the caller would like a callback.</summary>
    public string Offer { get; set; }
    /// <summary>Asks whether the number they are calling from is the right one.</summary>
    public string ConfirmNumber { get; set; }
    /// <summary>Asks which number to call back.</summary>
    public string EnterNumber { get; set; }
    /// <summary>Said before hanging up once the callback is scheduled.</summary>
    public string Scheduled { get; set; }
    /// <summary>Said after a no or no usable answer.</summary>
    public string StayOnTheLine { get; set; }
    /// <summary>Said when a callback turns out not to be available.</summary>
    public string Unavailable { get; set; }
    /// <summary>Said when the person answers the callback.</summary>
    public string Connecting { get; set; }
}

/// <summary>Takes the caller out of the queue they are waiting in; a QueueLeft event follows.</summary>
public sealed class LeaveQueue : BotAction;

/// <summary>
/// Asks the queue to call the person back instead of holding. Only valid after the queue offered it.
/// A QueueCallbackScheduled or QueueCallbackRefused event follows.
/// </summary>
public sealed class RequestCallback : BotAction
{
    /// <summary>The number to call back; null uses the number the caller is on.</summary>
    public string Number { get; set; }
}
