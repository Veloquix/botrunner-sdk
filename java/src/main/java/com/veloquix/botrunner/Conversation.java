package com.veloquix.botrunner;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.veloquix.botrunner.actions.AskAudio;
import com.veloquix.botrunner.actions.AskQuestion;
import com.veloquix.botrunner.actions.BackgroundListener;
import com.veloquix.botrunner.actions.BotAction;
import com.veloquix.botrunner.actions.Connect;
import com.veloquix.botrunner.actions.ConnectCall;
import com.veloquix.botrunner.actions.DialConnection;
import com.veloquix.botrunner.actions.DialSkill;
import com.veloquix.botrunner.actions.EndConversation;
import com.veloquix.botrunner.actions.EnterQueue;
import com.veloquix.botrunner.actions.KeywordTrigger;
import com.veloquix.botrunner.actions.LeaveQueue;
import com.veloquix.botrunner.actions.LLMChat;
import com.veloquix.botrunner.actions.LLMOnePass;
import com.veloquix.botrunner.actions.LLMToolResults;
import com.veloquix.botrunner.actions.NLPAnalysis;
import com.veloquix.botrunner.actions.PlayAudio;
import com.veloquix.botrunner.actions.Question;
import com.veloquix.botrunner.actions.RecordMessage;
import com.veloquix.botrunner.actions.RequestCallback;
import com.veloquix.botrunner.actions.SendDTMF;
import com.veloquix.botrunner.actions.SendSMS;
import com.veloquix.botrunner.actions.StopListener;
import com.veloquix.botrunner.actions.Talk;
import com.veloquix.botrunner.actions.ToolResult;
import com.veloquix.botrunner.actions.TransferToBot;
import com.veloquix.botrunner.actions.TranslationStrategy;
import com.veloquix.botrunner.events.BotEvent;
import com.veloquix.botrunner.internal.Defaults;
import com.veloquix.botrunner.internal.Json;
import com.veloquix.botrunner.internal.SecretCipher;
import com.veloquix.botrunner.internal.WebhookRequest;
import com.veloquix.botrunner.internal.WebhookResponse;
import com.veloquix.botrunner.internal.WellKnown;
import com.veloquix.botrunner.internal.WireVariable;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * One turn of a conversation. BotRunner calls your bot whenever something happens; this tells you what
 * happened ({@link #event()}), what the conversation knows ({@link #variables()}, {@link #tags()},
 * {@link #transcript()}), and collects what you want done next ({@link #say}, {@link #ask},
 * {@link #add} and friends). Whatever you queue is sent when your handler returns.
 */
public final class Conversation {
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(30);

    private final WebhookRequest request;
    private final MessageCatalog messages;
    private final List<BotAction> actions = new ArrayList<>();
    private final UUID id;
    private final String accountId;
    private final String applicationId;
    private final Connection primary;
    private final Connection secondary;
    private final Variables variables;
    private final Tags tags;
    private final Sender sender;
    private final List<TranscriptLine> transcript;
    private final List<String> secretNames;
    private final List<String> files;
    private final ChannelType channel;

    Conversation(WebhookRequest request, String accountId, String applicationId, MessageCatalog messages) {
        if (request == null) {
            throw new BotRunnerException("The webhook request was empty.");
        }

        this.request = request;
        this.messages = messages != null ? messages : new MessageCatalog();
        this.id = Defaults.or(request.conversationId(), WellKnown.EMPTY_ID);
        this.accountId = accountId;
        this.applicationId = applicationId;

        Channels current = Defaults.or(request.currentChannels(), new Channels(null, null, null));
        this.primary = request.primaryConnection() != null
                ? request.primaryConnection()
                : new Connection(request.connectionId(), current);
        this.secondary = request.secondaryConnection();
        this.variables = new Variables(request.variables());
        this.tags = new Tags(request.tags());
        this.sender = new Sender(variables);
        this.transcript = Defaults.list(request.transcript());
        this.secretNames = Defaults.list(request.secretNames());
        this.files = Defaults.list(request.files());
        this.channel = resolveChannel();
    }

    /**
     * Builds a conversation from the JSON body of a webhook call, without checking where it came from.
     * Meant for unit-testing your bot.
     */
    public static Conversation fromJson(String json) {
        return fromJson(json, null, null, null);
    }

    /**
     * Builds a conversation from the JSON body of a webhook call, with the message catalog your bot
     * reads its wording from. Meant for unit-testing your bot.
     */
    public static Conversation fromJson(String json, MessageCatalog messages) {
        return fromJson(json, null, null, messages);
    }

    /**
     * Builds a conversation from the JSON body of a webhook call, with the account id, application id
     * and message catalog your bot would see; each may be null. Meant for unit-testing your bot.
     */
    public static Conversation fromJson(String json, String accountId, String applicationId, MessageCatalog messages) {
        try {
            return parse(json.getBytes(StandardCharsets.UTF_8), accountId, applicationId, messages);
        } catch (JsonProcessingException ex) {
            throw new BotRunnerException("The webhook request could not be read.", ex);
        }
    }

    static Conversation parse(byte[] json, String accountId, String applicationId, MessageCatalog messages)
            throws JsonProcessingException {
        try {
            return new Conversation(Json.WIRE.readValue(json, WebhookRequest.class), accountId, applicationId, messages);
        } catch (JsonProcessingException ex) {
            throw ex;
        } catch (IOException ex) {
            // Reading from a byte array does no I/O, so anything else is still a malformed body.
            throw new BotRunnerException("The webhook request could not be read.", ex);
        }
    }

    /** The conversation's id. */
    public UUID id() {
        return id;
    }

    /** The account the call is for. */
    public String accountId() {
        return accountId;
    }

    /** The application the call is for. */
    public String applicationId() {
        return applicationId;
    }

    /** False once every channel has closed; nothing more can be said or asked. */
    public boolean isActive() {
        return request.active();
    }

    /** What just happened. An event this SDK does not know is an {@code UnknownEvent}. */
    public BotEvent event() {
        return request.state();
    }

    /** The name of the action the event relates to, or null at the start of a conversation. */
    public String lastAction() {
        return request.lastAction();
    }

    /**
     * The channel the event happened on, and the default for what you say next. Null when the
     * conversation spans several channels and the event is not tied to one; name the channel yourself then.
     */
    public ChannelType channel() {
        return channel;
    }

    /** The person who reached the bot (or whom the bot reached). */
    public Connection primary() {
        return primary;
    }

    /** A second party the bot dialed, typically an agent; null until there is one. */
    public Connection secondary() {
        return secondary;
    }

    /** The person's phone number, from the call or text channel. */
    public String userNumber() {
        Channels channels = primary.channels();
        if (channels.phone() != null && channels.phone().userNumber() != null) {
            return channels.phone().userNumber();
        }

        return channels.SMS() != null ? channels.SMS().userNumber() : null;
    }

    /** The bot's phone number the person called or texted. */
    public String botNumber() {
        Channels channels = primary.channels();
        if (channels.phone() != null && channels.phone().botNumber() != null) {
            return channels.phone().botNumber();
        }

        return channels.SMS() != null ? channels.SMS().botNumber() : null;
    }

    /** The conversation's variables. */
    public Variables variables() {
        return variables;
    }

    /** The conversation's tags. */
    public Tags tags() {
        return tags;
    }

    /** Who is writing, for web chat, email and text conversations. */
    public Sender sender() {
        return sender;
    }

    /** Everything said so far, oldest first. */
    public List<TranscriptLine> transcript() {
        return transcript;
    }

    /** What is known about the person from earlier conversations; null when nothing was looked up. */
    public CustomerHistory customerHistory() {
        return request.customerHistory();
    }

    /** The names of the application's secrets; fetch values with {@link #getSecret}. */
    public List<String> secretNames() {
        return secretNames;
    }

    /** The paths of the files attached to the application; fetch one with {@link #getFile}. */
    public List<String> files() {
        return files;
    }

    /** The actions queued so far this turn, in order. */
    public List<BotAction> actions() {
        return Collections.unmodifiableList(actions);
    }

    /**
     * The language the bot speaks and listens in, as a code from {@link Languages}. Starts as US English
     * and stays set for the rest of the conversation.
     */
    public String language() {
        return variables.get(WellKnown.CURRENT_LANGUAGE, WellKnown.DEFAULT_LANGUAGE);
    }

    /** Sets the language the bot speaks and listens in, as a code from {@link Languages}. */
    public void setLanguage(String languageCode) {
        if (languageCode == null || languageCode.isBlank()) {
            throw new BotRunnerException("Language needs a language code such as en-US.");
        }

        variables.set(WellKnown.CURRENT_LANGUAGE, languageCode.trim());
    }

    /** A counter for your own retry logic, kept across turns. Starts at zero. */
    public int failures() {
        return variables.getInt(WellKnown.FAILURE_COUNT).orElse(0);
    }

    /** Sets the counter for your own retry logic. */
    public void setFailures(int failures) {
        variables.set(WellKnown.FAILURE_COUNT, failures);
    }

    /**
     * The IANA time zone the bot works in, e.g. {@code America/Chicago}. LLM chats are told the current
     * date and time in it. Null when unset, which means US Central.
     */
    public String timeZone() {
        String value = variables.get(WellKnown.TIME_ZONE);
        return value == null || value.isBlank() ? null : value.trim();
    }

    /** Sets the IANA time zone the bot works in; null or blank clears it. */
    public void setTimeZone(String timeZone) {
        variables.set(WellKnown.TIME_ZONE, timeZone == null || timeZone.isBlank() ? null : timeZone.trim());
    }

    /** Whether this conversation is remembered for the next time the person gets in touch. */
    public boolean saveCustomerHistory() {
        return flag(WellKnown.SAVE_CUSTOMER_HISTORY);
    }

    /** Sets whether this conversation is remembered for the next time the person gets in touch. */
    public void setSaveCustomerHistory(boolean save) {
        variables.set(WellKnown.SAVE_CUSTOMER_HISTORY, save);
    }

    /** Your own notes to store with the remembered conversation. */
    public String customerHistoryDetails() {
        return variables.get(WellKnown.CUSTOMER_HISTORY_DETAILS);
    }

    /** Sets your own notes to store with the remembered conversation. */
    public void setCustomerHistoryDetails(String details) {
        variables.set(WellKnown.CUSTOMER_HISTORY_DETAILS, details);
    }

    /**
     * Whether the conversation stays reachable for a while after it ends, so the person can pick it back
     * up by text, chat or email.
     */
    public boolean parkConversation() {
        return flag(WellKnown.PARK_CONVERSATION);
    }

    /** Sets whether the conversation stays reachable for a while after it ends. */
    public void setParkConversation(boolean park) {
        variables.set(WellKnown.PARK_CONVERSATION, park);
    }

    /** How many minutes a parked conversation stays reachable; null means the default of 15. */
    public Integer parkingMinutes() {
        int minutes = variables.getInt(WellKnown.PARKING_MINUTES).orElse(0);
        return minutes > 0 ? minutes : null;
    }

    /** Sets how many minutes a parked conversation stays reachable; null goes back to the default. */
    public void setParkingMinutes(Integer minutes) {
        variables.set(WellKnown.PARKING_MINUTES, minutes != null && minutes > 0 ? minutes : null);
    }

    /**
     * Tells BotRunner how else this person may get in touch: a phone number, an email address, or a code
     * they will type into a web chat ({@code code:123456}). Anything arriving from one of them joins this
     * conversation instead of starting a new one.
     */
    public void expectContacts(String... contacts) {
        List<String> all = new ArrayList<>();
        List<String> candidates = new ArrayList<>(List.of(variables.get(WellKnown.EXPECTED_CONTACTS, "").split(",")));
        if (contacts != null) {
            candidates.addAll(Arrays.asList(contacts));
        }

        for (String candidate : candidates) {
            String contact = candidate == null ? "" : candidate.trim();
            if (!contact.isEmpty() && all.stream().noneMatch(contact::equalsIgnoreCase)) {
                all.add(contact);
            }
        }

        if (!all.isEmpty()) {
            variables.set(WellKnown.EXPECTED_CONTACTS, String.join(",", all));
        }
    }

    /**
     * The wording of a message from the catalog in the conversation's language. Throws when the catalog
     * has no such message in that language.
     */
    public String text(String key) {
        String text = messages.find(key, language());
        if (text == null) {
            throw new BotRunnerException("There is no message '" + key + "' for language " + language() + ".");
        }

        return text;
    }

    /**
     * Says something, in the conversation's language on the conversation's channel. Returns the action
     * so you can chain options such as phone-only wording or a voice.
     */
    public Talk say(String name, String message) {
        return queue(new Talk(name, message));
    }

    /**
     * Asks a question and returns it so you can chain what answers it accepts, e.g.
     * {@code conversation.ask("age", "How old are you?").acceptNumber()}. The answer arrives as the next event.
     */
    public AskQuestion ask(String name, String message) {
        return queue(new AskQuestion(name, message));
    }

    /** Asks a question by playing your own audio (raw 16-bit, 8 kHz, mono PCM) instead of speaking text. */
    public AskAudio askWithAudio(String name, byte[] audio) {
        return queue(new AskAudio(name, audio).channel(ChannelType.PHONE));
    }

    /** Plays audio on the call: raw 16-bit, 8 kHz, mono PCM. */
    public PlayAudio playAudio(String name, byte[] audio) {
        return queue(new PlayAudio(name, audio));
    }

    /** Presses phone keys on the call, e.g. to get through another system's menu. */
    public SendDTMF sendDTMF(String name, String keys) {
        return queue(new SendDTMF(name, keys));
    }

    /** Sends a one-off text message, to the person the bot is talking to unless you set a number on it. */
    public SendSMS sendSMS(String name, String message) {
        return queue(new SendSMS(name, message));
    }

    /**
     * Interprets text you already have without saying anything; the result arrives as an
     * NLPAnalysisComplete event. Set instructions, intents, entities, or any mix on the returned action.
     */
    public NLPAnalysis analyze(String name, String text) {
        return queue(new NLPAnalysis(name, text));
    }

    /** Answers an LLMToolCalls event with the results of the functions the model asked for. */
    public LLMToolResults answerToolCalls(String name, String chatName, ToolResult... results) {
        return queue(new LLMToolResults(name, chatName, results));
    }

    /**
     * Starts listening in the background of a call for any of the keywords; a ListenerTriggered event
     * arrives when one is heard. The action name doubles as the listener's name.
     */
    public BackgroundListener listen(String name, String... keywords) {
        return queue(new BackgroundListener(name, new KeywordTrigger(name, keywords)));
    }

    /** Stops every background listener, or only the one you name on the returned action. */
    public StopListener stopListening(String name) {
        return queue(new StopListener(name));
    }

    /**
     * Calls a second party while the caller stays with the bot. A ConnectionMade or ConnectionMissed
     * event follows; bridge the two with {@link #connect}.
     */
    public DialConnection dial(String name, String to) {
        return queue(new DialConnection(name, to));
    }

    /** Rings every available agent holding the named skill and takes the first to answer. */
    public DialSkill dialSkill(String name, String skillName) {
        return queue(new DialSkill(name).skillName(skillName));
    }

    /**
     * Puts the caller through to whoever answers the named skill's ring, in one request. A single
     * ConnectCallFinished event follows, saying how it went.
     */
    public ConnectCall connectCallToSkill(String name, String skillName) {
        return queue(new ConnectCall(name).skillName(skillName));
    }

    /**
     * The same to one destination: {@link ConnectCall#agent}, {@link ConnectCall#location}, or a phone
     * number.
     */
    public ConnectCall connectCall(String name, String to) {
        return queue(new ConnectCall(name).to(to));
    }

    /** Bridges the caller and the party the bot dialed so they can talk. */
    public Connect connect(String name) {
        return queue(new Connect(name));
    }

    /**
     * Bridges the two parties with live translation between the caller's language (the conversation's)
     * and the agent's.
     */
    public Connect connectWithTranslation(String name, String agentLanguage) {
        return queue(new Connect(name).strategy(new TranslationStrategy(agentLanguage)));
    }

    /**
     * Puts the caller in a call queue. Queue events follow; set the callback offer on the returned action
     * to let BotRunner offer a callback itself when the queue has one to offer.
     */
    public EnterQueue enterQueue(String name, UUID queueId) {
        return queue(new EnterQueue(name, queueId));
    }

    /** Takes the caller out of the queue they are waiting in. */
    public LeaveQueue leaveQueue(String name) {
        return queue(new LeaveQueue(name));
    }

    /** Asks the queue to call the person back, on the number they are calling from unless you set one. */
    public RequestCallback requestCallback(String name) {
        return queue(new RequestCallback(name));
    }

    /** Hands the caller to another of your bots; a reason set on the returned action is passed along to it. */
    public TransferToBot transferToBot(String name, UUID applicationId) {
        return queue(new TransferToBot(name, applicationId));
    }

    /** Takes a voicemail, starting at the beep. Say your own prompt first. */
    public RecordMessage recordMessage(String name) {
        return queue(new RecordMessage(name).language(language()));
    }

    /** Ends the conversation once everything queued before it has finished. */
    public EndConversation end(String name) {
        return queue(new EndConversation(name));
    }

    /**
     * Queues any action. Use this for the ones without a shortcut method, such as an {@code LLMChat}.
     * A missing language or channel is filled in from the conversation.
     */
    public Conversation add(BotAction action) {
        Objects.requireNonNull(action, "action");

        switch (action) {
            case Talk talk -> {
                if (talk.language() == null) {
                    talk.language(language());
                }

                talk.channel(orDefault(talk.channel()));
            }
            case Question<?> question -> {
                if (question.language() == null) {
                    question.language(language());
                }

                question.channel(orDefault(question.channel()));
                requireOpenChannel(question);
            }
            case LLMChat chat -> chat.channel(orDefault(chat.channel()));
            case BackgroundListener listener -> {
                if (listener.language() == null) {
                    listener.language(language());
                }
            }
            case Connect connect when connect.strategy() instanceof TranslationStrategy translation -> {
                if (translation.userLanguage() == null) {
                    translation.userLanguage(language());
                }
            }
            default -> {
            }
        }

        actions.add(action);
        return this;
    }

    /** The value of one of the application's secrets. Pass your bot's own application token. */
    public String getSecret(String applicationToken, String name) {
        Map<String, String> secrets = getSecrets(applicationToken, List.of(name));
        if (!secrets.containsKey(name)) {
            throw new BotRunnerException("BotRunner returned no secret '" + name + "'.");
        }

        return secrets.get(name);
    }

    /**
     * The values of several of the application's secrets, by name. Every name must be one of
     * {@link #secretNames()}. Pass your bot's own application token.
     */
    public Map<String, String> getSecrets(String applicationToken, Collection<String> names) {
        String body;
        try {
            body = Json.WIRE.writeValueAsString(Map.of("names", new LinkedHashSet<>(names)));
        } catch (JsonProcessingException ex) {
            throw new BotRunnerException("The secret names could not be sent.", ex);
        }

        HttpRequest message = resource("v1/conversations/" + id + "/secrets", applicationToken)
                .header("Content-Type", "application/json; charset=utf-8")
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                .build();
        HttpResponse<byte[]> response = send(message, "secrets");

        Map<String, String> opened = new LinkedHashMap<>();
        try {
            JsonNode secrets = Json.WIRE.readTree(response.body()).path("secrets");
            for (Map.Entry<String, JsonNode> secret : secrets.properties()) {
                opened.put(secret.getKey(),
                        SecretCipher.open(request.secretKey(), secret.getKey(), secret.getValue().asText(null)));
            }
        } catch (IOException ex) {
            throw new BotRunnerException("BotRunner's answer for secrets could not be read.", ex);
        }

        return Collections.unmodifiableMap(opened);
    }

    /**
     * One of the files attached to the application. The path must be one of {@link #files()}. Pass your
     * bot's own application token.
     */
    public BotFile getFile(String applicationToken, String path) {
        List<String> segments = new ArrayList<>();
        for (String segment : path.replaceAll("^/+|/+$", "").split("/", -1)) {
            segments.add(escape(segment));
        }

        HttpRequest message = resource("v1/conversations/" + id + "/files/" + String.join("/", segments), applicationToken)
                .GET()
                .build();
        HttpResponse<byte[]> response = send(message, "file '" + path + "'");

        return new BotFile(path, response.headers().firstValue("Content-Type").orElse(null), response.body());
    }

    /**
     * The JSON body that answers the webhook call: the queued actions plus what changed in the variables
     * and tags.
     */
    public String toResponseJson() {
        try {
            return Json.WIRE.writeValueAsString(buildResponse());
        } catch (JsonProcessingException ex) {
            throw new BotRunnerException("The response could not be written.", ex);
        }
    }

    private WebhookResponse buildResponse() {
        for (BotAction action : actions) {
            check(action);
        }

        List<Map<String, Object>> dataUpdates = new ArrayList<>();

        List<String> removedVariables = variables.removedNames();
        if (!removedVariables.isEmpty()) {
            dataUpdates.add(update("RemoveVariables", "names", removedVariables));
        }

        Map<String, WireVariable> changedVariables = variables.changed();
        if (!changedVariables.isEmpty()) {
            dataUpdates.add(update("SetVariables", "variables", changedVariables));
        }

        List<String> addedTags = tags.added();
        if (!addedTags.isEmpty()) {
            dataUpdates.add(update("AddTags", "tags", addedTags));
        }

        List<String> removedTags = tags.removed();
        if (!removedTags.isEmpty()) {
            dataUpdates.add(update("RemoveTags", "tags", removedTags));
        }

        return new WebhookResponse(id, List.copyOf(actions), dataUpdates);
    }

    private static Map<String, Object> update(String type, String property, Object value) {
        Map<String, Object> update = new LinkedHashMap<>();
        update.put("type", type);
        update.put(property, value);
        return update;
    }

    private <T extends BotAction> T queue(T action) {
        add(action);
        return action;
    }

    private ChannelType resolveChannel() {
        if (event() != null && event().channel() != null) {
            return event().channel();
        }

        Channels channels = primary.channels();
        if (channels.phone() != null && channels.SMS() == null) {
            return ChannelType.PHONE;
        }

        if (channels.SMS() != null && channels.phone() == null) {
            return ChannelType.SMS;
        }

        return channels.chat() != null ? ChannelType.CHAT : null;
    }

    private ChannelType orDefault(ChannelType requested) {
        if (requested != null && requested != ChannelType.UNKNOWN) {
            return requested;
        }

        return channel != null ? channel : ChannelType.UNKNOWN;
    }

    private void requireOpenChannel(Question<?> question) {
        if (!WellKnown.EMPTY_ID.equals(question.connectionId())) {
            return;
        }

        // A text needs no open channel: asking by SMS starts one. A call or a web chat has to exist already.
        ChannelType asked = question.channel();
        if (asked == ChannelType.PHONE && channel != ChannelType.PHONE && primary.channels().phone() == null) {
            throw new BotRunnerException("There is no phone call on this conversation to ask on.");
        }

        if (asked == ChannelType.CHAT && channel != ChannelType.CHAT && primary.channels().chat() == null) {
            throw new BotRunnerException("There is no web chat on this conversation; only the person can open one.");
        }
    }

    private boolean flag(String name) {
        return "true".equalsIgnoreCase(variables.get(name));
    }

    private HttpRequest.Builder resource(String relative, String applicationToken) {
        String base = request.botRunnerUrl();
        if (base == null || base.isBlank()) {
            throw new BotRunnerException("Secrets and files are not available for this conversation.");
        }

        return HttpRequest.newBuilder(URI.create(base.replaceAll("/+$", "") + "/" + relative))
                .timeout(REQUEST_TIMEOUT)
                .header("Authorization", "Bearer " + applicationToken);
    }

    private static HttpResponse<byte[]> send(HttpRequest message, String what) {
        HttpResponse<byte[]> response;
        try {
            response = Http.CLIENT.send(message, HttpResponse.BodyHandlers.ofByteArray());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new BotRunnerException("The request for " + what + " was interrupted.", ex);
        } catch (IOException ex) {
            throw new BotRunnerException("BotRunner could not be reached for " + what + ".", ex);
        }

        if (response.statusCode() < 200 || response.statusCode() > 299) {
            String detail = new String(response.body(), StandardCharsets.UTF_8);
            throw new BotRunnerException(
                    ("BotRunner refused " + what + ": " + response.statusCode() + ". " + detail).stripTrailing());
        }

        return response;
    }

    // Percent-encodes everything but letters, digits and - . _ ~ so a segment can never add a path separator.
    private static String escape(String segment) {
        return URLEncoder.encode(segment, StandardCharsets.UTF_8)
                .replace("+", "%20")
                .replace("*", "%2A")
                .replace("%7E", "~");
    }

    private void check(BotAction action) {
        if (action instanceof Question<?> question) {
            requireOpenChannel(question);
        }

        String missing = switch (action) {
            case Talk talk when talk.message() == null -> "a message";
            case AskQuestion question when question.message() == null -> "a message";
            case AskAudio question when isEmpty(question.audio()) -> "audio";
            case PlayAudio play when isEmpty(play.audio()) -> "audio";
            case SendDTMF dtmf when dtmf.keys() == null || dtmf.keys().isEmpty() -> "keys";
            case NLPAnalysis analysis when analysis.text() == null -> "text";
            case LLMChat chat when chat.prompt() == null -> "a prompt";
            case LLMOnePass pass when pass.prompt() == null -> "a prompt";
            case LLMOnePass pass when pass.input() == null -> "input";
            case LLMToolResults results when results.chatName() == null || results.chatName().isEmpty() -> "a chat name";
            default -> null;
        };

        if (missing != null) {
            throw new BotRunnerException(
                    "The " + action.getClass().getSimpleName() + " action '" + action.name() + "' needs " + missing + ".");
        }
    }

    private static boolean isEmpty(byte[] bytes) {
        return bytes == null || bytes.length == 0;
    }

    /** Created on first use so that a bot that never fetches secrets or files never starts an HTTP client. */
    private static final class Http {
        static final HttpClient CLIENT = HttpClient.newBuilder().connectTimeout(REQUEST_TIMEOUT).build();
    }
}
