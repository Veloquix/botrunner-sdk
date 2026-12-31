using System;
using System.Collections.Generic;
using System.Globalization;
using System.Linq;
using System.Net.Http;
using System.Net.Http.Headers;
using System.Net.Http.Json;
using System.Text.Json;
using System.Threading;
using System.Threading.Tasks;
using Veloquix.BotRunner.Actions;
using Veloquix.BotRunner.Events;
using Veloquix.BotRunner.Internal;

namespace Veloquix.BotRunner;

/// <summary>
/// One turn of a conversation. BotRunner calls your bot whenever something happens; this tells you what
/// happened (<see cref="Event"/>), what the conversation knows (<see cref="Variables"/>,
/// <see cref="Tags"/>, <see cref="Transcript"/>), and collects what you want done next (<see cref="Say"/>,
/// <see cref="Ask"/>, <see cref="Add"/> and friends). Whatever you queue is sent when your handler returns.
/// </summary>
public sealed class Conversation
{
    private static readonly HttpClient Http = new() { Timeout = TimeSpan.FromSeconds(30) };

    private readonly WebhookRequest _request;
    private readonly MessageCatalog _messages;
    private readonly List<BotAction> _actions = [];

    internal Conversation(WebhookRequest request, string accountId, string applicationId, MessageCatalog messages)
    {
        _request = request ?? throw new BotRunnerException("The webhook request was empty.");
        _messages = messages ?? new MessageCatalog();

        AccountId = accountId;
        ApplicationId = applicationId;
        Primary = request.PrimaryConnection ?? new Connection { Id = request.ConnectionId, Channels = request.CurrentChannels };
        Primary.Channels ??= request.CurrentChannels ?? new Channels();
        Secondary = request.SecondaryConnection;
        Variables = new Variables(request.Variables);
        Tags = new Tags(request.Tags);
        Sender = new Sender(Variables);
        Transcript = request.Transcript ?? [];
        SecretNames = request.SecretNames ?? [];
        Files = request.Files ?? [];
        Event = request.State ?? new UnknownEvent { Type = string.Empty };
        Channel = ResolveChannel();
    }

    /// <summary>
    /// Builds a conversation from the JSON body of a webhook call, without checking where it came from.
    /// Meant for unit-testing your bot.
    /// </summary>
    public static Conversation FromJson(string json, string accountId = null, string applicationId = null, MessageCatalog messages = null)
        => new(JsonSerializer.Deserialize<WebhookRequest>(json, Json.Wire), accountId, applicationId, messages);

    public Guid Id => _request.ConversationId;
    public string AccountId { get; }
    public string ApplicationId { get; }

    /// <summary>False once every channel has closed; nothing more can be said or asked.</summary>
    public bool IsActive => _request.IsActive;

    /// <summary>What just happened. Never null; an event this SDK does not know is an <see cref="UnknownEvent"/>.</summary>
    public BotEvent Event { get; }

    /// <summary>The name of the action the event relates to, or null at the start of a conversation.</summary>
    public string LastAction => _request.LastAction;

    /// <summary>
    /// The channel the event happened on, and the default for what you say next. Null when the
    /// conversation spans several channels and the event is not tied to one; name the channel yourself then.
    /// </summary>
    public ChannelType? Channel { get; }

    /// <summary>The person who reached the bot (or whom the bot reached).</summary>
    public Connection Primary { get; }

    /// <summary>A second party the bot dialed, typically an agent; null until there is one.</summary>
    public Connection Secondary { get; }

    /// <summary>The person's phone number, from the call or text channel.</summary>
    public string UserNumber => Primary.Channels.Phone?.UserNumber ?? Primary.Channels.SMS?.UserNumber;

    /// <summary>The bot's phone number the person called or texted.</summary>
    public string BotNumber => Primary.Channels.Phone?.BotNumber ?? Primary.Channels.SMS?.BotNumber;

    public Variables Variables { get; }
    public Tags Tags { get; }

    /// <summary>Who is writing, for web chat, email and text conversations.</summary>
    public Sender Sender { get; }

    /// <summary>Everything said so far, oldest first.</summary>
    public IReadOnlyList<TranscriptLine> Transcript { get; }

    /// <summary>What is known about the person from earlier conversations; null when nothing was looked up.</summary>
    public CustomerHistory CustomerHistory => _request.CustomerHistory;

    /// <summary>The names of the application's secrets; fetch values with <see cref="GetSecretAsync"/>.</summary>
    public IReadOnlyList<string> SecretNames { get; }

    /// <summary>The paths of the files attached to the application; fetch one with <see cref="GetFileAsync"/>.</summary>
    public IReadOnlyList<string> Files { get; }

    /// <summary>The actions queued so far this turn, in order.</summary>
    public IReadOnlyList<BotAction> Actions => _actions;

    /// <summary>
    /// The language the bot speaks and listens in, as a code from <see cref="Languages"/>. Starts as
    /// US English and stays set for the rest of the conversation.
    /// </summary>
    public string Language
    {
        get => Variables[WellKnown.CurrentLanguage] ?? WellKnown.DefaultLanguage;
        set
        {
            if (string.IsNullOrWhiteSpace(value))
            {
                throw new BotRunnerException("Language needs a language code such as en-US.");
            }

            Variables[WellKnown.CurrentLanguage] = value.Trim();
        }
    }

    /// <summary>A counter for your own retry logic, kept across turns. Starts at zero.</summary>
    public int Failures
    {
        get => int.TryParse(Variables[WellKnown.FailureCount], NumberStyles.Integer, CultureInfo.InvariantCulture, out var count) ? count : 0;
        set => Variables[WellKnown.FailureCount] = value.ToString(CultureInfo.InvariantCulture);
    }

    /// <summary>
    /// The IANA time zone the bot works in, e.g. <c>America/Chicago</c>. LLM chats are told the current
    /// date and time in it. Null when unset, which means US Central.
    /// </summary>
    public string TimeZone
    {
        get => string.IsNullOrWhiteSpace(Variables[WellKnown.TimeZone]) ? null : Variables[WellKnown.TimeZone].Trim();
        set => Variables[WellKnown.TimeZone] = string.IsNullOrWhiteSpace(value) ? null : value.Trim();
    }

    /// <summary>Whether this conversation is remembered for the next time the person gets in touch.</summary>
    public bool SaveCustomerHistory
    {
        get => Flag(WellKnown.SaveCustomerHistory);
        set => Variables[WellKnown.SaveCustomerHistory] = value ? "true" : "false";
    }

    /// <summary>Your own notes to store with the remembered conversation.</summary>
    public string CustomerHistoryDetails
    {
        get => Variables[WellKnown.CustomerHistoryDetails];
        set => Variables[WellKnown.CustomerHistoryDetails] = value;
    }

    /// <summary>
    /// Whether the conversation stays reachable for a while after it ends, so the person can pick it
    /// back up by text, chat or email.
    /// </summary>
    public bool ParkConversation
    {
        get => Flag(WellKnown.ParkConversation);
        set => Variables[WellKnown.ParkConversation] = value ? "true" : "false";
    }

    /// <summary>How many minutes a parked conversation stays reachable; null means the default of 15.</summary>
    public int? ParkingMinutes
    {
        get => int.TryParse(Variables[WellKnown.ParkingMinutes], NumberStyles.Integer, CultureInfo.InvariantCulture, out var minutes) && minutes > 0 ? minutes : null;
        set => Variables[WellKnown.ParkingMinutes] = value is > 0 ? value.Value.ToString(CultureInfo.InvariantCulture) : null;
    }

    /// <summary>
    /// Tells BotRunner how else this person may get in touch: a phone number, an email address, or a
    /// code they will type into a web chat (<c>code:123456</c>). Anything arriving from one of them joins
    /// this conversation instead of starting a new one.
    /// </summary>
    public void ExpectContacts(params string[] contacts)
    {
        var all = (Variables[WellKnown.ExpectedContacts] ?? string.Empty)
            .Split(',', StringSplitOptions.RemoveEmptyEntries | StringSplitOptions.TrimEntries)
            .Concat((contacts ?? []).Where(contact => !string.IsNullOrWhiteSpace(contact)).Select(contact => contact.Trim()))
            .Distinct(StringComparer.OrdinalIgnoreCase)
            .ToList();

        if (all.Count > 0)
        {
            Variables[WellKnown.ExpectedContacts] = string.Join(",", all);
        }
    }

    /// <summary>
    /// The wording of a message from the catalog in the conversation's language. Throws when the catalog
    /// has no such message in that language.
    /// </summary>
    public string Text(string key)
        => _messages.Find(key, Language)
           ?? throw new BotRunnerException($"There is no message '{key}' for language {Language}.");

    /// <summary>
    /// Says something. <paramref name="spokenMessage"/> is optional phone-only wording (pronunciation
    /// hints or SSML); the channel and language default to the conversation's.
    /// </summary>
    public Conversation Say(string name, string message, string spokenMessage = null, ChannelType? channel = null,
        string language = null, string voice = null, bool usesSSML = false, Guid connectionId = default)
        => Add(new Talk
        {
            Name = name, Message = message, SpokenMessage = spokenMessage, ChannelType = channel ?? default,
            LanguageCode = language, Voice = voice, UsesSSML = usesSSML, ConnectionId = connectionId
        });

    /// <summary>
    /// Asks a question and returns it so you can chain what answers it accepts, e.g.
    /// <c>conversation.Ask("age", "How old are you?").AcceptNumber()</c>. The answer arrives as the next event.
    /// </summary>
    public Question Ask(string name, string message, string spokenMessage = null, ChannelType? channel = null,
        string language = null, string voice = null, bool usesSSML = false, Guid connectionId = default)
    {
        var question = new AskQuestion
        {
            Name = name, Message = message, SpokenMessage = spokenMessage, ChannelType = channel ?? default,
            LanguageCode = language, Voice = voice, UsesSSML = usesSSML, ConnectionId = connectionId
        };
        Add(question);
        return question;
    }

    /// <summary>Asks a question by playing your own audio (raw 16-bit, 8 kHz, mono PCM) instead of speaking text.</summary>
    public Question AskWithAudio(string name, byte[] audio, int repeatCount = 0, string language = null, Guid connectionId = default)
    {
        var question = new AskAudio
        {
            Name = name, Output = new AudioOutput { Audio = audio, RepeatCount = repeatCount },
            ChannelType = ChannelType.Phone, LanguageCode = language, ConnectionId = connectionId
        };
        Add(question);
        return question;
    }

    /// <summary>Plays audio on the call: raw 16-bit, 8 kHz, mono PCM, repeated <paramref name="repeatCount"/> extra times.</summary>
    public Conversation PlayAudio(string name, byte[] audio, int repeatCount = 0, Guid connectionId = default)
        => Add(new PlayAudio { Name = name, Audio = audio, RepeatCount = repeatCount, ConnectionId = connectionId });

    /// <summary>Presses phone keys on the call, e.g. to get through another system's menu.</summary>
    public Conversation SendDTMF(string name, string keys, Guid connectionId = default)
        => Add(new SendDTMF { Name = name, Keys = keys, ConnectionId = connectionId });

    /// <summary>Sends a one-off text message, to the person the bot is talking to unless a number is given.</summary>
    public Conversation SendSMS(string name, string message, string toNumber = null)
        => Add(new SendSMS { Name = name, Message = message, ToNumber = toNumber });

    /// <summary>
    /// Interprets text you already have without saying anything; the result arrives as an
    /// NLPAnalysisComplete event. Give instructions, intents, entities, or any mix.
    /// </summary>
    public Conversation Analyze(string name, string text, string instructions = null, IEnumerable<NLPIntent> intents = null,
        IEnumerable<NLPEntity> entities = null, bool sensitive = false)
        => Add(new NLPAnalysis
        {
            Name = name, Text = text, Instructions = instructions, Intents = intents?.ToList() ?? [],
            Entities = entities?.ToList() ?? [], Sensitive = sensitive
        });

    /// <summary>Answers an LLMToolCalls event with the results of the functions the model asked for.</summary>
    public Conversation AnswerToolCalls(string name, string chatName, params ToolResult[] results)
        => Add(new LLMToolResults { Name = name, ChatName = chatName, Results = results.ToList() });

    /// <summary>
    /// Starts listening in the background of a call for any of the keywords; a ListenerTriggered event
    /// arrives when one is heard. The action name doubles as the listener's name.
    /// </summary>
    public Conversation Listen(string name, IEnumerable<string> keywords, bool stopOnTrigger = false,
        bool interruptCurrentStep = true, string language = null, Guid connectionId = default)
        => Add(new BackgroundListener
        {
            Name = name, Triggers = [new KeywordTrigger(name, keywords.ToArray())], StopOnTrigger = stopOnTrigger,
            InterruptCurrentStep = interruptCurrentStep, LanguageCode = language, ConnectionId = connectionId
        });

    /// <summary>Stops the named background listener, or every listener when no name is given.</summary>
    public Conversation StopListening(string name, string listenerName = null, Guid connectionId = default)
        => Add(new StopListener { Name = name, ListenerName = listenerName ?? string.Empty, ConnectionId = connectionId });

    /// <summary>
    /// Calls a second party while the caller stays with the bot. A ConnectionMade or ConnectionMissed
    /// event follows; bridge the two with <see cref="Connect"/>.
    /// </summary>
    public Conversation Dial(string name, string to, int timeoutSeconds = 30, bool presentCallerNumber = false,
        bool detectAnsweringMachine = true)
        => Add(new DialConnection
        {
            Name = name, To = to, TimeoutSeconds = timeoutSeconds, PresentCallerNumber = presentCallerNumber,
            DetectAnsweringMachine = detectAnsweringMachine
        });

    /// <summary>Rings every available agent holding the named skill and takes the first to answer.</summary>
    public Conversation DialSkill(string name, string skillName, int timeoutSeconds = 30, bool useQueue = false)
        => Add(new DialSkill { Name = name, SkillName = skillName, TimeoutSeconds = timeoutSeconds, UseQueue = useQueue });

    /// <summary>
    /// Puts the caller through to whoever answers the named skill's ring, in one request. A single
    /// ConnectCallFinished event follows, saying how it went.
    /// </summary>
    /// <param name="politeHangup">Said to whoever answers once the caller has hung up; left unset, the ring stops instead.</param>
    public Conversation ConnectCallToSkill(string name, string skillName, string politeHangup = null, int timeoutSeconds = 30)
        => Add(new ConnectCall { Name = name, SkillName = skillName, PoliteHangup = politeHangup, TimeoutSeconds = timeoutSeconds });

    /// <summary>
    /// The same to one destination: <see cref="Actions.ConnectCall.Agent"/>,
    /// <see cref="Actions.ConnectCall.Location"/>, or a phone number.
    /// </summary>
    /// <param name="politeHangup">Said to whoever answers once the caller has hung up; left unset, the ring stops instead.</param>
    public Conversation ConnectCall(string name, string to, string politeHangup = null, int timeoutSeconds = 30)
        => Add(new ConnectCall { Name = name, To = to, PoliteHangup = politeHangup, TimeoutSeconds = timeoutSeconds });

    /// <summary>Bridges the caller and the party the bot dialed so they can talk.</summary>
    public Conversation Connect(string name, CloseStrategy onHangup = CloseStrategy.EndOnHangup)
        => Add(new Connect { Name = name, OnHangup = onHangup });

    /// <summary>
    /// Bridges the two parties with live translation between the caller's language (the conversation's,
    /// unless given) and the agent's.
    /// </summary>
    public Conversation ConnectWithTranslation(string name, string agentLanguage, string userLanguage = null,
        CloseStrategy onHangup = CloseStrategy.EndOnHangup)
        => Add(new Connect
        {
            Name = name, OnHangup = onHangup,
            Strategy = new TranslationStrategy { AgentLanguage = agentLanguage, UserLanguage = userLanguage }
        });

    /// <summary>
    /// Puts the caller in a call queue. Queue events follow; set <paramref name="offerCallback"/> to let
    /// BotRunner offer a callback itself when the queue has one to offer.
    /// </summary>
    public Conversation EnterQueue(string name, Guid queueId, int updateEverySeconds = 60, bool offerCallback = false)
        => Add(new EnterQueue { Name = name, QueueId = queueId, UpdateEverySeconds = updateEverySeconds, OfferCallback = offerCallback });

    /// <summary>Takes the caller out of the queue they are waiting in.</summary>
    public Conversation LeaveQueue(string name) => Add(new LeaveQueue { Name = name });

    /// <summary>Asks the queue to call the person back, on the number they are calling from unless one is given.</summary>
    public Conversation RequestCallback(string name, string number = null)
        => Add(new RequestCallback { Name = name, Number = number });

    /// <summary>Hands the caller to another of your bots; <paramref name="reason"/> is passed along to it.</summary>
    public Conversation TransferToBot(string name, Guid applicationId, string reason = null, int timeoutSeconds = 20)
        => Add(new TransferToBot { Name = name, ApplicationId = applicationId, Reason = reason, TimeoutSeconds = timeoutSeconds });

    /// <summary>Takes a voicemail, starting at the beep. Say your own prompt first.</summary>
    public Conversation RecordMessage(string name, Guid? skillId = null, int maxSeconds = 120)
        => Add(new RecordMessage { Name = name, SkillId = skillId, MaxSeconds = maxSeconds, LanguageCode = Language });

    /// <summary>Ends the conversation once everything queued before it has finished.</summary>
    public Conversation End(string name) => Add(new EndConversation { Name = name });

    /// <summary>
    /// Queues any action. Use this for the ones without a shortcut method, such as an
    /// <see cref="LLMChat"/>. A missing language or channel is filled in from the conversation.
    /// </summary>
    public Conversation Add(BotAction action)
    {
        ArgumentNullException.ThrowIfNull(action);

        switch (action)
        {
            case Talk talk:
                talk.LanguageCode ??= Language;
                talk.ChannelType = OrDefault(talk.ChannelType);
                break;
            case Question question:
                question.LanguageCode ??= Language;
                question.ChannelType = OrDefault(question.ChannelType);
                if (question.ConnectionId == Guid.Empty)
                {
                    RequireOpenChannel(question.ChannelType);
                }

                break;
            case LLMChat chat:
                chat.ChannelType = OrDefault(chat.ChannelType);
                break;
            case BackgroundListener listener:
                listener.LanguageCode ??= Language;
                break;
            case Connect { Strategy: TranslationStrategy translation }:
                translation.UserLanguage ??= Language;
                break;
        }

        _actions.Add(action);
        return this;
    }

    /// <summary>The value of one of the application's secrets. Pass your bot's own application token.</summary>
    public async Task<string> GetSecretAsync(string applicationToken, string name, CancellationToken cancellationToken = default)
        => (await GetSecretsAsync(applicationToken, [name], cancellationToken))[name];

    /// <summary>
    /// The values of several of the application's secrets, by name. Every name must be one of
    /// <see cref="SecretNames"/>. Pass your bot's own application token.
    /// </summary>
    public async Task<IReadOnlyDictionary<string, string>> GetSecretsAsync(string applicationToken, IEnumerable<string> names,
        CancellationToken cancellationToken = default)
    {
        using var message = Resource(HttpMethod.Post, $"v1/conversations/{Id}/secrets", applicationToken);
        message.Content = JsonContent.Create(new SecretsRequest { Names = names.Distinct().ToList() }, options: Json.Wire);

        using var response = await Http.SendAsync(message, cancellationToken);
        await EnsureSuccessAsync(response, "secrets", cancellationToken);

        var body = await response.Content.ReadFromJsonAsync<SecretsResponse>(Json.Wire, cancellationToken);
        return (body?.Secrets ?? []).ToDictionary(s => s.Key, s => SecretCipher.Open(_request.SecretKey, s.Key, s.Value));
    }

    /// <summary>
    /// One of the files attached to the application. The path must be one of <see cref="Files"/>. Pass
    /// your bot's own application token.
    /// </summary>
    public async Task<BotFile> GetFileAsync(string applicationToken, string path, CancellationToken cancellationToken = default)
    {
        var escaped = string.Join('/', path.Trim('/').Split('/').Select(Uri.EscapeDataString));
        using var message = Resource(HttpMethod.Get, $"v1/conversations/{Id}/files/{escaped}", applicationToken);

        using var response = await Http.SendAsync(message, cancellationToken);
        await EnsureSuccessAsync(response, $"file '{path}'", cancellationToken);

        return new BotFile
        {
            Path = path,
            ContentType = response.Content.Headers.ContentType?.ToString(),
            Content = await response.Content.ReadAsByteArrayAsync(cancellationToken)
        };
    }

    /// <summary>The JSON body that answers the webhook call: the queued actions plus what changed in the variables and tags.</summary>
    public string ToResponseJson() => JsonSerializer.Serialize(BuildResponse(), Json.Wire);

    internal WebhookResponse BuildResponse()
    {
        foreach (var action in _actions)
        {
            Check(action);
        }

        var response = new WebhookResponse { ConversationId = Id, Actions = _actions.ToList() };

        var removedVariables = Variables.RemovedNames();
        if (removedVariables.Count > 0)
        {
            response.DataUpdates.Add(new RemoveVariables { Names = removedVariables });
        }

        var changedVariables = Variables.Changed();
        if (changedVariables.Count > 0)
        {
            response.DataUpdates.Add(new SetVariables { Variables = changedVariables });
        }

        var addedTags = Tags.Added();
        if (addedTags.Count > 0)
        {
            response.DataUpdates.Add(new AddTags { Tags = addedTags });
        }

        var removedTags = Tags.Removed();
        if (removedTags.Count > 0)
        {
            response.DataUpdates.Add(new RemoveTags { Tags = removedTags });
        }

        return response;
    }

    private ChannelType? ResolveChannel()
    {
        if (Event.Channel != null)
        {
            return Event.Channel;
        }

        var channels = Primary.Channels;
        if (channels.Phone != null && channels.SMS == null)
        {
            return ChannelType.Phone;
        }

        if (channels.SMS != null && channels.Phone == null)
        {
            return ChannelType.SMS;
        }

        return channels.Chat != null ? ChannelType.Chat : null;
    }

    private ChannelType OrDefault(ChannelType channel)
        => channel != ChannelType.Unknown ? channel : Channel ?? ChannelType.Unknown;

    private void RequireOpenChannel(ChannelType channel)
    {
        // A text needs no open channel: asking by SMS starts one. A call or a web chat has to exist already.
        if (channel == ChannelType.Phone && Channel != ChannelType.Phone && Primary.Channels.Phone == null)
        {
            throw new BotRunnerException("There is no phone call on this conversation to ask on.");
        }

        if (channel == ChannelType.Chat && Channel != ChannelType.Chat && Primary.Channels.Chat == null)
        {
            throw new BotRunnerException("There is no web chat on this conversation; only the person can open one.");
        }
    }

    private bool Flag(string name) => string.Equals(Variables[name], "true", StringComparison.OrdinalIgnoreCase);

    private HttpRequestMessage Resource(HttpMethod method, string relative, string applicationToken)
    {
        if (string.IsNullOrWhiteSpace(_request.BotRunnerUrl))
        {
            throw new BotRunnerException("Secrets and files are not available for this conversation.");
        }

        var message = new HttpRequestMessage(method, new Uri(new Uri(_request.BotRunnerUrl.TrimEnd('/') + "/"), relative));
        message.Headers.Authorization = new AuthenticationHeaderValue("Bearer", applicationToken);
        return message;
    }

    private static async Task EnsureSuccessAsync(HttpResponseMessage response, string what, CancellationToken cancellationToken)
    {
        if (response.IsSuccessStatusCode)
        {
            return;
        }

        var detail = await response.Content.ReadAsStringAsync(cancellationToken);
        throw new BotRunnerException($"BotRunner refused {what}: {(int)response.StatusCode} {response.ReasonPhrase}. {detail}".TrimEnd());
    }

    private static void Check(BotAction action)
    {
        var missing = action switch
        {
            Talk { Message: null } => "a message",
            AskQuestion { Message: null } => "a message",
            AskAudio { Output: null } or AskAudio { Output.Audio: null or { Length: 0 } } => "audio",
            PlayAudio { Audio: null or { Length: 0 } } => "audio",
            SendDTMF { Keys: null or "" } => "keys",
            NLPAnalysis { Text: null } => "text",
            LLMChat { Prompt: null } => "a prompt",
            LLMOnePass { Prompt: null } => "a prompt",
            LLMOnePass { Input: null } => "input",
            LLMToolResults { ChatName: null or "" } => "a chat name",
            _ => null
        };

        if (missing != null)
        {
            throw new BotRunnerException($"The {action.GetType().Name} action '{action.Name}' needs {missing}.");
        }
    }
}
