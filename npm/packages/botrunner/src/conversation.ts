import type {
  AskAudio,
  AskQuestion,
  BotAction,
  NLPEntity,
  NLPIntent,
  QuestionAction,
  ToolResult,
} from "./actions.js";
import type { ChannelType, CloseStrategy } from "./enums.js";
import { BotRunnerError } from "./errors.js";
import type { BotEvent } from "./events.js";
import { parseRequest, type WebhookRequest } from "./internal/parse.js";
import { isObject } from "./internal/reader.js";
import { openSecret } from "./internal/secretCipher.js";
import { WellKnown } from "./internal/wellKnown.js";
import { actionToWire, checkAction, type Wire } from "./internal/wire.js";
import { MessageCatalog } from "./messages.js";
import { BotFile, type Connection, type CustomerHistory, type TranscriptLine } from "./models.js";
import { Question } from "./question.js";
import { Sender } from "./sender.js";
import { Tags } from "./tags.js";
import { Variables } from "./variables.js";

const resourceTimeoutMilliseconds = 30_000;

/** What {@link Conversation.fromJson} takes besides the webhook body. */
export interface ConversationOptions {
  /** The account the call is for, as `conversation.accountId`. */
  accountId?: string | undefined;
  /** The application the call is for, as `conversation.applicationId`. */
  applicationId?: string | undefined;
  /** The bot's wording, read with `conversation.text(key)`. */
  messages?: MessageCatalog | undefined;
}

/** What `say` and `ask` take besides the name and message. */
export interface SayOptions {
  /** Optional phone-only wording, for pronunciation hints or SSML. */
  spokenMessage?: string | undefined;
  /** Defaults to the channel the conversation is happening on. */
  channel?: ChannelType | undefined;
  /** Defaults to the conversation's language. */
  language?: string | undefined;
  /** A specific speech voice; leave out for the default. */
  voice?: string | undefined;
  /** Whether the wording is SSML. */
  usesSSML?: boolean | undefined;
  /** The connection to speak to; defaults to the primary connection. */
  connectionId?: string | undefined;
}

/** Lets a request to BotRunner be cancelled. */
export interface RequestOptions {
  /** Aborts the request when signalled. */
  signal?: AbortSignal | undefined;
}

/** The JSON body that answers a webhook call, as an object. */
export interface WebhookResponse {
  /** The conversation being answered. */
  conversationId: string;
  /** The actions to run, in order, as BotRunner reads them. */
  actions: Record<string, unknown>[];
  /** What changed in the variables and tags, as BotRunner reads it. */
  dataUpdates: Record<string, unknown>[];
}

/**
 * One turn of a conversation. BotRunner calls your bot whenever something happens; this tells you what
 * happened (`event`), what the conversation knows (`variables`, `tags`, `transcript`), and collects
 * what you want done next (`say`, `ask`, `add` and friends). Whatever you queue is sent when your
 * handler returns.
 */
export class Conversation {
  readonly #request: WebhookRequest;
  readonly #messages: MessageCatalog;
  readonly #actions: BotAction[] = [];

  /** The account the call is for. */
  readonly accountId: string | undefined;
  /** The application the call is for. */
  readonly applicationId: string | undefined;
  /**
   * The channel the event happened on, and the default for what you say next. `undefined` when the
   * conversation spans several channels and the event is not tied to one; name the channel yourself then.
   */
  readonly channel: ChannelType | undefined;
  /** The person who reached the bot (or whom the bot reached). */
  readonly primary: Connection;
  /** A second party the bot dialed, typically an agent; `undefined` until there is one. */
  readonly secondary: Connection | undefined;
  /** The conversation's variables. */
  readonly variables: Variables;
  /** The conversation's tags. */
  readonly tags: Tags;
  /** Who is writing, for web chat, email and text conversations. */
  readonly sender: Sender;
  /** Everything said so far, oldest first. */
  readonly transcript: readonly TranscriptLine[];
  /** The names of the application's secrets; fetch values with {@link Conversation.getSecret}. */
  readonly secretNames: readonly string[];
  /** The paths of the files attached to the application; fetch one with {@link Conversation.getFile}. */
  readonly files: readonly string[];

  private constructor(request: WebhookRequest, options: ConversationOptions) {
    this.#request = request;
    this.#messages = options.messages ?? new MessageCatalog();

    this.accountId = options.accountId;
    this.applicationId = options.applicationId;
    this.primary = request.primaryConnection ?? { id: request.connectionId, channels: request.currentChannels ?? {} };
    this.secondary = request.secondaryConnection;
    this.variables = new Variables(request.variables);
    this.tags = new Tags(request.tags);
    this.sender = new Sender(this.variables);
    this.transcript = request.transcript;
    this.secretNames = request.secretNames;
    this.files = request.files;
    this.channel = this.resolveChannel();
  }

  /**
   * Builds a conversation from the JSON body of a webhook call (as text or already parsed), without
   * checking where it came from. Meant for unit-testing your bot.
   */
  static fromJson(json: string | object, options: ConversationOptions = {}): Conversation {
    let body: unknown = json;
    if (typeof json === "string") {
      try {
        body = JSON.parse(json);
      } catch (error) {
        throw new BotRunnerError("The webhook request is not JSON.", { cause: error });
      }
    }

    if (!isObject(body)) {
      throw new BotRunnerError("The webhook request was empty.");
    }

    return new Conversation(parseRequest(body), options);
  }

  /** The conversation's id. */
  get id(): string {
    return this.#request.conversationId;
  }

  /** False once every channel has closed; nothing more can be said or asked. */
  get isActive(): boolean {
    return this.#request.isActive;
  }

  /** What just happened. An event this SDK does not know is an `UnknownEvent`, whose type is `Unknown`. */
  get event(): BotEvent {
    return this.#request.state;
  }

  /** The name of the action the event relates to, or `undefined` at the start of a conversation. */
  get lastAction(): string | undefined {
    return this.#request.lastAction;
  }

  /** The person's phone number, from the call or text channel. */
  get userNumber(): string | undefined {
    return this.primary.channels.phone?.userNumber ?? this.primary.channels.SMS?.userNumber;
  }

  /** The bot's phone number the person called or texted. */
  get botNumber(): string | undefined {
    return this.primary.channels.phone?.botNumber ?? this.primary.channels.SMS?.botNumber;
  }

  /** What is known about the person from earlier conversations; `undefined` when nothing was looked up. */
  get customerHistory(): CustomerHistory | undefined {
    return this.#request.customerHistory;
  }

  /** The actions queued so far this turn, in order. */
  get actions(): readonly BotAction[] {
    return this.#actions;
  }

  /**
   * The language the bot speaks and listens in, as a code from `Languages`. Starts as US English and
   * stays set for the rest of the conversation.
   */
  get language(): string {
    return this.variables.get(WellKnown.currentLanguage) ?? WellKnown.defaultLanguage;
  }

  set language(value: string) {
    if (typeof value !== "string" || value.trim() === "") {
      throw new BotRunnerError("Language needs a language code such as en-US.");
    }

    this.variables.set(WellKnown.currentLanguage, value.trim());
  }

  /** A counter for your own retry logic, kept across turns. Starts at zero. */
  get failures(): number {
    return wholeNumber(this.variables.get(WellKnown.failureCount)) ?? 0;
  }

  set failures(value: number) {
    this.variables.set(WellKnown.failureCount, Math.trunc(value));
  }

  /**
   * The IANA time zone the bot works in, e.g. `America/Chicago`. LLM chats are told the current
   * date and time in it. `undefined` when unset, which means US Central.
   */
  get timeZone(): string | undefined {
    return this.variables.get(WellKnown.timeZone)?.trim() || undefined;
  }

  set timeZone(value: string | undefined) {
    this.variables.set(WellKnown.timeZone, value?.trim() || undefined);
  }

  /** Whether this conversation is remembered for the next time the person gets in touch. */
  get saveCustomerHistory(): boolean {
    return this.flag(WellKnown.saveCustomerHistory);
  }

  set saveCustomerHistory(value: boolean) {
    this.variables.set(WellKnown.saveCustomerHistory, value ? "true" : "false");
  }

  /** Your own notes to store with the remembered conversation. */
  get customerHistoryDetails(): string | undefined {
    return this.variables.get(WellKnown.customerHistoryDetails);
  }

  set customerHistoryDetails(value: string | undefined) {
    this.variables.set(WellKnown.customerHistoryDetails, value);
  }

  /**
   * Whether the conversation stays reachable for a while after it ends, so the person can pick it
   * back up by text, chat or email.
   */
  get parkConversation(): boolean {
    return this.flag(WellKnown.parkConversation);
  }

  set parkConversation(value: boolean) {
    this.variables.set(WellKnown.parkConversation, value ? "true" : "false");
  }

  /** How many minutes a parked conversation stays reachable; `undefined` means the default of 15. */
  get parkingMinutes(): number | undefined {
    const minutes = wholeNumber(this.variables.get(WellKnown.parkingMinutes));
    return minutes !== undefined && minutes > 0 ? minutes : undefined;
  }

  set parkingMinutes(value: number | undefined) {
    this.variables.set(WellKnown.parkingMinutes, value != null && value > 0 ? Math.trunc(value) : undefined);
  }

  /**
   * Tells BotRunner how else this person may get in touch: a phone number, an email address, or a
   * code they will type into a web chat (`code:123456`). Anything arriving from one of them joins
   * this conversation instead of starting a new one.
   */
  expectContacts(...contacts: string[]): this {
    const all: string[] = [];
    const known = (this.variables.get(WellKnown.expectedContacts) ?? "").split(",");
    for (const contact of [...known, ...contacts]) {
      const trimmed = (contact ?? "").trim();
      if (trimmed !== "" && !all.some((other) => other.toUpperCase() === trimmed.toUpperCase())) {
        all.push(trimmed);
      }
    }

    if (all.length > 0) {
      this.variables.set(WellKnown.expectedContacts, all.join(","));
    }

    return this;
  }

  /**
   * The wording of a message from the catalog in the conversation's language. Throws when the catalog
   * has no such message in that language.
   */
  text(key: string): string {
    const text = this.#messages.find(key, this.language);
    if (text === undefined) {
      throw new BotRunnerError(`There is no message '${key}' for language ${this.language}.`);
    }

    return text;
  }

  /**
   * Says something. `options.spokenMessage` is optional phone-only wording (pronunciation hints or
   * SSML); the channel and language default to the conversation's.
   */
  say(name: string, message: string, options: SayOptions = {}): this {
    return this.add({ type: "Talk", name, message, ...spoken(options) });
  }

  /**
   * Asks a question and returns it so you can chain what answers it accepts, e.g.
   * `conversation.ask("age", "How old are you?").acceptNumber()`. The answer arrives as the next event.
   */
  ask(name: string, message: string, options: SayOptions = {}): Question {
    return this.addQuestion({ type: "AskQuestion", name, message, ...spoken(options) });
  }

  /** Asks a question by playing your own audio (raw 16-bit, 8 kHz, mono PCM) instead of speaking text. */
  askWithAudio(
    name: string,
    audio: Uint8Array,
    options: { repeatCount?: number | undefined; language?: string | undefined; connectionId?: string | undefined } = {},
  ): Question {
    return this.addQuestion({
      type: "AskAudio",
      name,
      output: { audio, repeatCount: options.repeatCount },
      channelType: "Phone",
      languageCode: options.language,
      connectionId: options.connectionId,
    });
  }

  /** Plays audio on the call: raw 16-bit, 8 kHz, mono PCM, repeated `options.repeatCount` extra times. */
  playAudio(
    name: string,
    audio: Uint8Array,
    options: { repeatCount?: number | undefined; connectionId?: string | undefined } = {},
  ): this {
    return this.add({ type: "PlayAudio", name, audio, ...options });
  }

  /** Presses phone keys on the call, e.g. to get through another system's menu. */
  sendDTMF(name: string, keys: string, options: { connectionId?: string | undefined } = {}): this {
    return this.add({ type: "SendDTMF", name, keys, ...options });
  }

  /** Sends a one-off text message, to the person the bot is talking to unless `options.toNumber` is given. */
  sendSMS(name: string, message: string, options: { toNumber?: string | undefined } = {}): this {
    return this.add({ type: "SendSMS", name, message, ...options });
  }

  /**
   * Interprets text you already have without saying anything; the result arrives as an
   * NLPAnalysisComplete event. Give instructions, intents, entities, or any mix.
   */
  analyze(
    name: string,
    text: string,
    options: {
      instructions?: string | undefined;
      intents?: NLPIntent[] | undefined;
      entities?: NLPEntity[] | undefined;
      sensitive?: boolean | undefined;
    } = {},
  ): this {
    return this.add({ type: "NLPAnalysis", name, text, ...options });
  }

  /** Answers an LLMToolCalls event with the results of the functions the model asked for. */
  answerToolCalls(name: string, chatName: string, ...results: ToolResult[]): this {
    return this.add({ type: "LLMToolResults", name, chatName, results });
  }

  /**
   * Starts listening in the background of a call for any of the keywords; a ListenerTriggered event
   * arrives when one is heard. The action name doubles as the listener's name.
   */
  listen(
    name: string,
    keywords: string[],
    options: {
      stopOnTrigger?: boolean | undefined;
      interruptCurrentStep?: boolean | undefined;
      language?: string | undefined;
      connectionId?: string | undefined;
    } = {},
  ): this {
    return this.add({
      type: "BackgroundListener",
      name,
      triggers: [{ type: "KeywordTrigger", name, keywords: [...keywords] }],
      stopOnTrigger: options.stopOnTrigger,
      interruptCurrentStep: options.interruptCurrentStep,
      languageCode: options.language,
      connectionId: options.connectionId,
    });
  }

  /** Stops the named background listener, or every listener when no `options.listenerName` is given. */
  stopListening(
    name: string,
    options: { listenerName?: string | undefined; connectionId?: string | undefined } = {},
  ): this {
    return this.add({ type: "StopListener", name, ...options });
  }

  /**
   * Calls a second party while the caller stays with the bot. A ConnectionMade or ConnectionMissed
   * event follows; bridge the two with {@link Conversation.connect}.
   */
  dial(
    name: string,
    to: string,
    options: {
      timeoutSeconds?: number | undefined;
      presentCallerNumber?: boolean | undefined;
      detectAnsweringMachine?: boolean | undefined;
    } = {},
  ): this {
    return this.add({ type: "DialConnection", name, to, ...options });
  }

  /** Rings every available agent holding the named skill and takes the first to answer. */
  dialSkill(
    name: string,
    skillName: string,
    options: { timeoutSeconds?: number | undefined; useQueue?: boolean | undefined } = {},
  ): this {
    return this.add({ type: "DialSkill", name, skillName, ...options });
  }

  /**
   * Puts the caller through to whoever answers the named skill's ring, in one request. A single
   * ConnectCallFinished event follows, saying how it went. `options.politeHangup` is said to whoever
   * answers once the caller has hung up; left unset, the ring stops instead.
   */
  connectCallToSkill(
    name: string,
    skillName: string,
    options: { politeHangup?: string | undefined; timeoutSeconds?: number | undefined } = {},
  ): this {
    return this.add({ type: "ConnectCall", name, skillName, ...options });
  }

  /**
   * The same to one destination: `ConnectCall.agent`, `ConnectCall.location`, or a phone number.
   * `options.politeHangup` is said to whoever answers once the caller has hung up; left unset, the
   * ring stops instead.
   */
  connectCall(
    name: string,
    to: string,
    options: { politeHangup?: string | undefined; timeoutSeconds?: number | undefined } = {},
  ): this {
    return this.add({ type: "ConnectCall", name, to, ...options });
  }

  /** Bridges the caller and the party the bot dialed so they can talk. */
  connect(name: string, options: { onHangup?: CloseStrategy | undefined } = {}): this {
    return this.add({ type: "Connect", name, ...options });
  }

  /**
   * Bridges the two parties with live translation between the caller's language (the conversation's,
   * unless `options.userLanguage` is given) and the agent's.
   */
  connectWithTranslation(
    name: string,
    agentLanguage: string,
    options: { userLanguage?: string | undefined; onHangup?: CloseStrategy | undefined } = {},
  ): this {
    return this.add({
      type: "Connect",
      name,
      onHangup: options.onHangup,
      strategy: { type: "TranslationStrategy", agentLanguage, userLanguage: options.userLanguage },
    });
  }

  /**
   * Puts the caller in a call queue. Queue events follow; set `options.offerCallback` to let
   * BotRunner offer a callback itself when the queue has one to offer.
   */
  enterQueue(
    name: string,
    queueId: string,
    options: { updateEverySeconds?: number | undefined; offerCallback?: boolean | undefined } = {},
  ): this {
    return this.add({ type: "EnterQueue", name, queueId, ...options });
  }

  /** Takes the caller out of the queue they are waiting in. */
  leaveQueue(name: string): this {
    return this.add({ type: "LeaveQueue", name });
  }

  /** Asks the queue to call the person back, on the number they are calling from unless one is given. */
  requestCallback(name: string, options: { number?: string | undefined } = {}): this {
    return this.add({ type: "RequestCallback", name, ...options });
  }

  /** Hands the caller to another of your bots; `options.reason` is passed along to it. */
  transferToBot(
    name: string,
    applicationId: string,
    options: { reason?: string | undefined; timeoutSeconds?: number | undefined } = {},
  ): this {
    return this.add({ type: "TransferToBot", name, applicationId, ...options });
  }

  /** Takes a voicemail, starting at the beep. Say your own prompt first. */
  recordMessage(name: string, options: { skillId?: string | undefined; maxSeconds?: number | undefined } = {}): this {
    return this.add({ type: "RecordMessage", name, ...options, languageCode: this.language });
  }

  /** Ends the conversation once everything queued before it has finished. */
  end(name: string): this {
    return this.add({ type: "EndConversation", name });
  }

  /**
   * Queues any action. Use this for the ones without a shortcut method, such as an `LLMChat`. A
   * missing language or channel is filled in from the conversation.
   */
  add(action: BotAction): this {
    this.#actions.push(this.prepare(action));
    return this;
  }

  /** The value of one of the application's secrets. Pass your bot's own application token. */
  async getSecret(applicationToken: string, name: string, options: RequestOptions = {}): Promise<string> {
    const secrets = await this.getSecrets(applicationToken, [name], options);
    const value = secrets[name];
    if (value === undefined) {
      throw new BotRunnerError(`BotRunner did not return the secret '${name}'.`);
    }

    return value;
  }

  /**
   * The values of several of the application's secrets, by name. Every name must be one of
   * `secretNames`. Pass your bot's own application token.
   */
  async getSecrets(
    applicationToken: string,
    names: readonly string[],
    options: RequestOptions = {},
  ): Promise<Record<string, string>> {
    const response = await this.resource("POST", `v1/conversations/${this.id}/secrets`, applicationToken, options, {
      names: [...new Set(names)],
    });
    await ensureSuccess(response, "secrets");

    const body: unknown = await response.json();
    const sealed = isObject(body) && isObject(body.secrets) ? body.secrets : {};
    const secrets: Record<string, string> = {};
    for (const [name, value] of Object.entries(sealed)) {
      secrets[name] = openSecret(this.#request.secretKey, name, typeof value === "string" ? value : undefined);
    }

    return secrets;
  }

  /**
   * One of the files attached to the application. The path must be one of `files`. Pass your bot's
   * own application token.
   */
  async getFile(applicationToken: string, path: string, options: RequestOptions = {}): Promise<BotFile> {
    const escaped = path.replace(/^\/+|\/+$/g, "").split("/").map(encodeURIComponent).join("/");
    const response = await this.resource("GET", `v1/conversations/${this.id}/files/${escaped}`, applicationToken, options);
    await ensureSuccess(response, `file '${path}'`);

    return new BotFile(
      path,
      response.headers.get("content-type") ?? undefined,
      new Uint8Array(await response.arrayBuffer()),
    );
  }

  /** The JSON body that answers the webhook call: the queued actions plus what changed in the variables and tags. */
  toResponseJson(): string {
    // Writing JSON drops the members that were never set, which is how BotRunner expects them.
    return JSON.stringify(this.buildResponse(), (_key, value: unknown) => (value === null ? undefined : value));
  }

  /** The same as {@link Conversation.toResponseJson}, as an object. */
  toResponse(): WebhookResponse {
    return JSON.parse(this.toResponseJson()) as WebhookResponse;
  }

  private buildResponse(): Wire {
    for (const action of this.#actions) {
      checkAction(action);
    }

    const dataUpdates: Wire[] = [];

    const removedVariables = this.variables.removedNames();
    if (removedVariables.length > 0) {
      dataUpdates.push({ type: "RemoveVariables", names: removedVariables });
    }

    const changedVariables = this.variables.changed();
    if (Object.keys(changedVariables).length > 0) {
      dataUpdates.push({ type: "SetVariables", variables: changedVariables });
    }

    const addedTags = this.tags.added();
    if (addedTags.length > 0) {
      dataUpdates.push({ type: "AddTags", tags: addedTags });
    }

    const removedTags = this.tags.removed();
    if (removedTags.length > 0) {
      dataUpdates.push({ type: "RemoveTags", tags: removedTags });
    }

    return { conversationId: this.id, actions: this.#actions.map(actionToWire), dataUpdates };
  }

  private addQuestion(action: AskQuestion | AskAudio): Question {
    const prepared = this.prepare(action) as QuestionAction;
    this.#actions.push(prepared);
    return new Question(prepared);
  }

  /** Copies the action, filling in the language and channel the conversation implies. */
  private prepare(action: BotAction): BotAction {
    if (!isObject(action)) {
      throw new BotRunnerError("An action is needed.");
    }

    switch (action.type) {
      case "Talk":
        return {
          ...action,
          languageCode: action.languageCode ?? this.language,
          channelType: this.channelOrDefault(action.channelType),
        };
      case "AskQuestion":
      case "AskAudio": {
        const channelType = this.channelOrDefault(action.channelType);
        if (action.connectionId == null || action.connectionId === WellKnown.emptyId) {
          this.requireOpenChannel(channelType);
        }

        return {
          ...action,
          languageCode: action.languageCode ?? this.language,
          channelType,
          allowedInputs: [...(action.allowedInputs ?? [])],
        };
      }
      case "LLMChat":
        return { ...action, channelType: this.channelOrDefault(action.channelType) };
      case "BackgroundListener":
        return { ...action, languageCode: action.languageCode ?? this.language };
      case "Connect":
        return action.strategy?.type === "TranslationStrategy"
          ? { ...action, strategy: { ...action.strategy, userLanguage: action.strategy.userLanguage ?? this.language } }
          : { ...action };
      default:
        return { ...action };
    }
  }

  private resolveChannel(): ChannelType | undefined {
    if (this.event.channel !== undefined) {
      return this.event.channel;
    }

    const channels = this.primary.channels;
    if (channels.phone && !channels.SMS) {
      return "Phone";
    }

    if (channels.SMS && !channels.phone) {
      return "SMS";
    }

    return channels.chat ? "Chat" : undefined;
  }

  private channelOrDefault(channel: ChannelType | undefined): ChannelType {
    return channel !== undefined && channel !== "Unknown" ? channel : (this.channel ?? "Unknown");
  }

  private requireOpenChannel(channel: ChannelType): void {
    // A text needs no open channel: asking by SMS starts one. A call or a web chat has to exist already.
    if (channel === "Phone" && this.channel !== "Phone" && !this.primary.channels.phone) {
      throw new BotRunnerError("There is no phone call on this conversation to ask on.");
    }

    if (channel === "Chat" && this.channel !== "Chat" && !this.primary.channels.chat) {
      throw new BotRunnerError("There is no web chat on this conversation; only the person can open one.");
    }
  }

  private flag(name: string): boolean {
    return this.variables.get(name)?.toLowerCase() === "true";
  }

  private async resource(
    method: string,
    relative: string,
    applicationToken: string,
    options: RequestOptions,
    body?: unknown,
  ): Promise<Response> {
    const base = this.#request.botRunnerUrl;
    if (base === undefined || base.trim() === "") {
      throw new BotRunnerError("Secrets and files are not available for this conversation.");
    }

    const timeout = AbortSignal.timeout(resourceTimeoutMilliseconds);
    const headers: Record<string, string> = { authorization: `Bearer ${applicationToken}` };
    const init: RequestInit = {
      method,
      headers,
      signal: options.signal ? AbortSignal.any([options.signal, timeout]) : timeout,
    };
    if (body !== undefined) {
      headers["content-type"] = "application/json";
      init.body = JSON.stringify(body);
    }

    return fetch(new URL(relative, base.replace(/\/+$/, "") + "/"), init);
  }
}

function spoken(options: SayOptions) {
  return {
    spokenMessage: options.spokenMessage,
    channelType: options.channel,
    languageCode: options.language,
    voice: options.voice,
    usesSSML: options.usesSSML,
    connectionId: options.connectionId,
  };
}

function wholeNumber(text: string | undefined): number | undefined {
  return text !== undefined && /^\s*[+-]?\d+\s*$/.test(text) ? Number(text) : undefined;
}

async function ensureSuccess(response: Response, what: string): Promise<void> {
  if (response.ok) {
    return;
  }

  const detail = await response.text().catch(() => "");
  throw new BotRunnerError(`BotRunner refused ${what}: ${response.status} ${response.statusText}. ${detail}`.trimEnd());
}
