import type { ChannelType, CloseStrategy, InputMode } from "./enums.js";

/** What every action carries. */
export interface ActionBase {
  /**
   * The action's name. It comes back as `conversation.lastAction` so you know where the
   * conversation is.
   */
  name: string;
}

/** An action aimed at one connection. Leave the id out for the primary connection. */
export interface ConnectionActionBase extends ActionBase {
  /** The connection to act on; defaults to the primary connection. */
  connectionId?: string | undefined;
}

/** Says something to the person: spoken on a call, sent as a message elsewhere. */
export interface Talk extends ConnectionActionBase {
  type: "Talk";
  /** The text shown in chat and recorded in the transcript. */
  message: string;
  /** Optional phone-only wording, for pronunciation hints or SSML. */
  spokenMessage?: string | undefined;
  /** Whether the wording is SSML. */
  usesSSML?: boolean | undefined;
  /** Defaults to the conversation's language. */
  languageCode?: string | undefined;
  /** Defaults to the channel the conversation is happening on. */
  channelType?: ChannelType | undefined;
  /** A specific speech voice; leave out for the default. */
  voice?: string | undefined;
  /** Whether the message is kept in the transcript. Defaults to true. */
  record?: boolean | undefined;
}

/** Plays audio on a call: raw 16-bit, 8 kHz, mono PCM. */
export interface PlayAudio extends ConnectionActionBase {
  type: "PlayAudio";
  /** The audio to play. */
  audio: Uint8Array;
  /** How many extra times to play it after the first. */
  repeatCount?: number | undefined;
  /** Defaults to the phone channel. */
  channelType?: ChannelType | undefined;
}

/** Presses phone keys on the call, in order: 0-9, *, #, A-D. */
export interface SendDTMF extends ConnectionActionBase {
  type: "SendDTMF";
  /** The keys to press. */
  keys: string;
}

/** Sends a one-off text message that expects no reply. */
export interface SendSMS extends ActionBase {
  type: "SendSMS";
  /** Leave out to text the person the bot is talking to. */
  toNumber?: string | undefined;
  /** The message to send. */
  message: string;
}

/** Stops everything playing or pending on the connection, including an open question. */
export interface ClearAudio extends ConnectionActionBase {
  type: "ClearAudio";
}

/** Closes one channel of a connection and leaves the others open. */
export interface CloseChannel extends ConnectionActionBase {
  type: "CloseChannel";
  /** The channel to close. */
  channel: ChannelType;
}

/** Ends the conversation. Nothing added after it will run. */
export interface EndConversation extends ConnectionActionBase {
  type: "EndConversation";
}

/**
 * Takes a voicemail: beeps, then records until the caller hangs up, goes quiet, presses a key or runs
 * out of time. Say your own "leave a message" prompt first.
 */
export interface RecordMessage extends ConnectionActionBase {
  type: "RecordMessage";
  /** The skill whose team receives the message; leave out to leave it for the whole account. */
  skillId?: string | undefined;
  /** The longest recording allowed. Defaults to 120. */
  maxSeconds?: number | undefined;
  /** The language the caller is expected to speak. */
  languageCode?: string | undefined;
}

/** An intent the text can be classified into. */
export interface NLPIntent {
  /** The intent's name; it comes back as the chosen intent. */
  name: string;
  /** What the intent means. */
  description: string;
}

/** A value to pull out of the text. */
export interface NLPEntity {
  /** The entity's name; the extracted value comes back under it. */
  name: string;
  /** What to look for. */
  description?: string | undefined;
  /** string, integer, number, boolean, or object. Defaults to string. */
  dataType?: string | undefined;
  /** Restricts the value to one of these. */
  allowedValues?: string[] | undefined;
  /** Nested members when the data type is object. */
  properties?: NLPEntity[] | undefined;
  /** Whether the value must be found. */
  required?: boolean | undefined;
}

/**
 * Interprets text you already have, without saying anything: follow instructions, pick an intent,
 * extract entities, or any mix. The result arrives as an NLPAnalysisComplete event.
 */
export interface NLPAnalysis extends ConnectionActionBase {
  type: "NLPAnalysis";
  /** The text to interpret. */
  text: string;
  /** What you want to learn about the text, in plain language. */
  instructions?: string | undefined;
  /** The intents to choose between. */
  intents?: NLPIntent[] | undefined;
  /** The values to extract. */
  entities?: NLPEntity[] | undefined;
  /** Set when the text may contain sensitive information. */
  sensitive?: boolean | undefined;
}

/**
 * Hands a stretch of the conversation to a language model. The model talks with the person, may call
 * the tools in the prompt (LLMToolCalls events, answered with an {@link LLMToolResults} action), and
 * finishes with an LLMComplete event carrying one of the expected outcomes. Include a
 * {@link RequestInput} tool so the model can converse.
 */
export interface LLMChat extends ConnectionActionBase {
  type: "LLMChat";
  /** Identifies the chat in later events; defaults to the action name. */
  chatName?: string | undefined;
  /** Defaults to the channel the conversation is happening on. */
  channelType?: ChannelType | undefined;
  /** What the chat is for. */
  prompt: Prompt;
  /** The person's words that start the chat, typically the answer that led you here. */
  initialMessage?: string | undefined;
  /** The most turns the model may take before the chat is failed. Defaults to 5. */
  maxRounds?: number | undefined;
  /** Set when the chat may involve sensitive information. */
  sensitive?: boolean | undefined;
  /** Whether the person may answer the model on a different channel. */
  allowOmnichannel?: boolean | undefined;
  /** Substitutions applied to everything the model says. */
  replacements?: Replacement[] | undefined;
  /** Substitutions applied to speech only, never to chat text or the transcript. */
  spokenReplacements?: Replacement[] | undefined;
  /** A specific speech voice; leave out for the default. */
  voice?: string | undefined;
}

/**
 * One input, one answer, no conversation: the model never speaks to the person. It may call tools and
 * then returns one of the expected outcomes as an LLMComplete event. Good for a judgement call inside
 * a scripted bot.
 */
export interface LLMOnePass extends ConnectionActionBase {
  type: "LLMOnePass";
  /** Identifies the run in later events; defaults to the action name. */
  chatName?: string | undefined;
  /** What the run is for. */
  prompt: Prompt;
  /** The text to process. */
  input: string;
  /** The most tool rounds before the run is failed. Defaults to 3. */
  maxRounds?: number | undefined;
  /** Set when the run may involve sensitive information. */
  sensitive?: boolean | undefined;
}

/** Your answer to an LLMToolCalls event: one result per call. The chat then continues. */
export interface LLMToolResults extends ConnectionActionBase {
  type: "LLMToolResults";
  /** The chat that asked, as named on the event. */
  chatName: string;
  /** One result per call. */
  results: ToolResult[];
}

/**
 * What one function returned, or why it could not run. Set `error` instead of `values` to report
 * that the function could not run; the model is told.
 */
export interface ToolResult {
  /** The function's name. */
  name: string;
  /** The returned values, keyed by the response names the function declared. */
  values?: Record<string, string> | undefined;
  /** Why the function could not run. */
  error?: string | undefined;
}

/** A regular-expression substitution; matching is case-insensitive. */
export interface Replacement {
  /** The regular expression to look for. */
  regex: string;
  /** What to put in its place. */
  value: string;
}

/**
 * What an LLM chat is for. You describe the job; BotRunner writes the actual prompt. Set `path` to
 * keep the description in a JSON file attached to the application instead; the file's contents then
 * replace every other property.
 */
export interface Prompt {
  /** The path of a prompt file, as listed in `conversation.files`. */
  path?: string | undefined;
  /** What the model is trying to get done for the person. */
  topic?: string | undefined;
  /** How the model should behave while doing it. */
  role?: string | undefined;
  /**
   * Reference material the model can draw on: the text itself, or `{ path }` to read it from a file
   * attached to the application.
   */
  documentation?: string | DocumentationFile | undefined;
  /** What the model can use during the chat. */
  tools?: Tool[] | undefined;
  /** The ways the chat can finish. The model picks one and fills in its data. */
  outcomes?: ExpectedOutcome[] | undefined;
  /** Facts about this conversation to hand to the model. */
  properties?: Field[] | undefined;
  /** The longest the model may take. Defaults to 35. */
  maxSeconds?: number | undefined;
  /** The most rounds the model may take in total. Defaults to 12. */
  maxTotalRounds?: number | undefined;
  /** The most rounds the model may spend talking with the person. Defaults to 5. */
  maxInteractiveRounds?: number | undefined;
}

/** Reference material read from a file attached to the application. */
export interface DocumentationFile {
  /** The file's path, as listed in `conversation.files`. */
  path: string;
}

/** Lets the model talk with the person. Without it the model can only use tools and finish. */
export interface RequestInput {
  type: "RequestInput";
  /** Defaults to `RequestInput`. */
  name?: string | undefined;
  /** Tells the model when to use it; has a sensible default. */
  description?: string | undefined;
}

/** Lets the model search a document collection. Set the collection name, search tags, or both. */
export interface DocumentSearch {
  type: "DocumentSearch";
  /** The tool's name. */
  name: string;
  /** Tells the model when to use it. */
  description: string;
  /** The collection to search. */
  collectionName?: string | undefined;
  /** Tags that narrow the search. */
  searchTags?: string[] | undefined;
}

/**
 * A function your bot implements. When the model calls it you receive an LLMToolCalls event with the
 * parameters it chose; answer with an {@link LLMToolResults} action.
 */
export interface FunctionCall {
  type: "FunctionCall";
  /** The function's name. */
  name: string;
  /** Tells the model when to call it. */
  description: string;
  /** What the model must supply. */
  parameters?: TypedField[] | undefined;
  /** What the function returns, in plain language. */
  responseDescription?: string | undefined;
  /** The values the function returns. */
  responseValues?: TypedField[] | undefined;
}

/** Something the model can use during a chat. The description tells it when. */
export type Tool = RequestInput | DocumentSearch | FunctionCall;

/** A named thing with a description the model reads. */
export interface Field {
  /** The field's name. */
  name: string;
  /** What the field is. */
  description: string;
}

/** A {@link Field} with a data type such as string, int or boolean. */
export interface TypedField extends Field {
  /** Defaults to string. */
  dataType?: string | undefined;
}

/**
 * One way an LLM chat can finish. The code comes back on the LLMComplete event so you can branch on
 * it. Build one with `ExpectedOutcome.text`, `ExpectedOutcome.values` or `ExpectedOutcome.JSON`.
 */
export interface ExpectedOutcome {
  /** The code you branch on. */
  code: string;
  /** A short name for the outcome. */
  name: string;
  /** Tells the model when to pick this outcome. */
  description: string;
  /** The shape of the data the outcome returns; leave out for none. */
  data?: OutcomeData | undefined;
}

/** An outcome that returns a piece of text. */
export interface TextOutcomeData {
  type: "TextOutcomeData";
  /** Tells the model what to put in the text. */
  howToPopulate?: string | undefined;
}

/** An outcome that returns named values. */
export interface ValuesOutcomeData {
  type: "ValuesOutcomeData";
  /** The values to return. */
  values: Field[];
}

/** An outcome that returns a JSON document. */
export interface JSONOutcomeData {
  type: "JSONOutcomeData";
  /** A full JSON schema for the response. Use this or `properties`, not both. */
  schema?: string | undefined;
  /** The properties of the JSON object to return. */
  properties?: TypedField[] | undefined;
}

/** The shape of the data an outcome returns. */
export type OutcomeData = TextOutcomeData | ValuesOutcomeData | JSONOutcomeData;

/** Builds the common kinds of {@link ExpectedOutcome}. */
export const ExpectedOutcome = {
  /** An outcome that returns a piece of text; `howToPopulate` tells the model what to put in it. */
  text(code: string, name: string, description: string, howToPopulate?: string): ExpectedOutcome {
    return { code, name, description, data: { type: "TextOutcomeData", howToPopulate } };
  },

  /** An outcome that returns named values. */
  values(code: string, name: string, description: string, ...values: Field[]): ExpectedOutcome {
    return { code, name, description, data: { type: "ValuesOutcomeData", values } };
  },

  /**
   * An outcome that returns JSON: pass a JSON schema as a string for a document matching it, or
   * fields for a JSON object with those properties.
   */
  JSON(code: string, name: string, description: string, ...schemaOrProperties: [schema: string] | TypedField[]): ExpectedOutcome {
    const [first] = schemaOrProperties;
    const data: JSONOutcomeData =
      typeof first === "string"
        ? { type: "JSONOutcomeData", schema: first }
        : { type: "JSONOutcomeData", properties: schemaOrProperties as TypedField[] };
    return { code, name, description, data };
  },
} as const;

/** Phone: how long a question waits. A member left out keeps the default. */
export interface VoiceTimeouts {
  /** How long to wait in silence before giving up on an answer. */
  silenceMilliseconds?: number | undefined;
  /** How long a pause ends an answer. */
  pauseMilliseconds?: number | undefined;
}

/** Web chat and text messages: how long a question waits. A member left out keeps the default. */
export interface TextTimeouts {
  /** How long to wait for an answer; zero waits forever. */
  silenceSeconds?: number | undefined;
  /** How long to keep collecting follow-up messages as one answer. */
  pauseSeconds?: number | undefined;
}

/** What every question carries, however it is asked. */
export interface QuestionBase extends ConnectionActionBase {
  /** Defaults to the conversation's language. */
  languageCode?: string | undefined;
  /** Defaults to the channel the conversation is happening on. */
  channelType?: ChannelType | undefined;
  /** Phone timeouts. */
  voiceTimeouts?: VoiceTimeouts | undefined;
  /** Text message timeouts. */
  SMSTimeouts?: TextTimeouts | undefined;
  /** Web chat timeouts. */
  chatTimeouts?: TextTimeouts | undefined;
  /** Whether the question is kept in the transcript. Defaults to true. */
  recordQuestion?: boolean | undefined;
  /** Whether the answer is kept in the transcript. Defaults to true. */
  recordAnswer?: boolean | undefined;
  /** Treat what was heard so far as the answer if the caller hangs up mid-answer. */
  processOnHangup?: boolean | undefined;
  /** Whether the person can start answering before the question has finished playing. Defaults to true. */
  allowInterruption?: boolean | undefined;
  /** Whether the person may answer on a different channel than the one the question was asked on. */
  allowOmnichannel?: boolean | undefined;
  /** The kinds of answer the question accepts. */
  allowedInputs?: AllowedInput[] | undefined;
}

/** A question asked in words. */
export interface AskQuestion extends QuestionBase {
  type: "AskQuestion";
  /** The text shown in chat and recorded in the transcript. */
  message: string;
  /** Optional phone-only wording, for pronunciation hints or SSML. */
  spokenMessage?: string | undefined;
  /** Whether the wording is SSML. */
  usesSSML?: boolean | undefined;
  /** A specific speech voice; leave out for the default. */
  voice?: string | undefined;
  /** Set when the answer is expected to contain sensitive information. */
  sensitive?: boolean | undefined;
}

/** A question asked by playing audio you supply: raw 16-bit, 8 kHz, mono PCM. */
export interface AskAudio extends QuestionBase {
  type: "AskAudio";
  /** The audio to play. */
  output: AudioOutput;
}

/** Audio to play as a question. */
export interface AudioOutput {
  /** The audio: raw 16-bit, 8 kHz, mono PCM. */
  audio: Uint8Array;
  /** How many extra times to play it after the first. */
  repeatCount?: number | undefined;
}

/** A question of either kind. */
export type QuestionAction = AskQuestion | AskAudio;

/** Accepts a number, spoken or keyed. Lengths count digits. */
export interface NumericInput {
  type: "NumericInput";
  /** The fewest digits allowed. */
  minLength?: number | undefined;
  /** The most digits allowed. */
  maxLength?: number | undefined;
  /** Whether a decimal number is allowed. */
  allowDecimal?: boolean | undefined;
  /** A regular expression the answer must match. */
  pattern?: string | undefined;
  /** The phone key that ends keyed entry, e.g. "#". */
  finishKey?: string | undefined;
  /** Whether speech, the keypad, or both are accepted. Defaults to both. */
  mode?: InputMode | undefined;
}

/** Accepts free text, optionally limited by length or a regular expression. */
export interface StringInput {
  type: "StringInput";
  /** The shortest answer allowed. */
  minLength?: number | undefined;
  /** The longest answer allowed. */
  maxLength?: number | undefined;
  /** A regular expression the answer must match. */
  pattern?: string | undefined;
  /** The phone key that ends keyed entry, e.g. "#". */
  finishKey?: string | undefined;
  /** Whether speech, the keypad, or both are accepted. Defaults to both. */
  mode?: InputMode | undefined;
}

/** Accepts a yes or a no. */
export interface YesNoInput {
  type: "YesNoInput";
  /** Whether speech, the keypad, or both are accepted. Defaults to both. */
  mode?: InputMode | undefined;
}

/** Accepts one option from a menu. */
export interface DTMFInput {
  type: "DTMFInput";
  /** The menu's options. */
  options: MenuOption[];
  /** Whether speech, the keypad, or both are accepted. Defaults to both. */
  mode?: InputMode | undefined;
}

/** A menu option: the phone key that selects it and the spoken words that also do. */
export interface MenuOption {
  /** The phone key. */
  key: string;
  /** The words that also select the option. */
  keywords?: string[] | undefined;
}

/** The other things a person may say instead of answering. */
export interface OtherInputs {
  type: "OtherInputs";
  /** Lets the person say they do not know; arrives as a UserDoesntKnow event. */
  allowDontKnow?: boolean | undefined;
  /** Lets the person ask for help; arrives as a UserWantsHelp event. */
  allowHelp?: boolean | undefined;
  /** Lets the person ask for a moment; arrives as a UserNeedsTime event. */
  allowWait?: boolean | undefined;
  /** The longest the person may take. */
  maxWaitInMinutes?: number | undefined;
  /** Said when the person asks for a moment. */
  onWaitMessage?: string | undefined;
  /** Said when the wait runs out. */
  onWaitEndedMessage?: string | undefined;
}

/**
 * Has the answer interpreted for you: instructions to follow, intents to choose between, entities to
 * extract, or any mix. Arrives as an NLPAnswerReceived event.
 */
export interface NLPInput {
  type: "NLPInput";
  /** What you want to learn from the answer, in plain language. */
  instructions?: string | undefined;
  /** The intents to choose between. */
  intents?: NLPIntent[] | undefined;
  /** The values to extract. */
  entities?: NLPEntity[] | undefined;
}

/** Web chat: yes and no buttons. */
export interface WebchatYesNoInput {
  type: "WebchatYesNoInput";
  /** Defaults to "Yes". */
  yesLabel?: string | undefined;
  /** Defaults to "No". */
  noLabel?: string | undefined;
}

/** Web chat: a list of choices; the answer's value is the chosen option's value. */
export interface WebchatSelectionInput {
  type: "WebchatSelectionInput";
  /** The choices to show. */
  options: Choice[];
}

/** One choice in a web chat list: what the person sees and the value you get back. */
export interface Choice {
  /** The value you get back. */
  value: string;
  /** What the person sees; defaults to the value. */
  label?: string | undefined;
}

/** Web chat: a date picker. Dates are ISO strings such as `2026-01-31`. */
export interface WebchatDateInput {
  type: "WebchatDateInput";
  /** The earliest date that can be picked. */
  minimum?: string | undefined;
  /** The latest date that can be picked. */
  maximum?: string | undefined;
}

/** Web chat: a time picker. Times are ISO strings such as `09:00:00` or `09:00`. */
export interface WebchatTimeInput {
  type: "WebchatTimeInput";
  /** The earliest time that can be picked. */
  minimum?: string | undefined;
  /** The latest time that can be picked. */
  maximum?: string | undefined;
  /** The spacing between the times offered. Defaults to 60. */
  stepSeconds?: number | undefined;
}

/** Web chat: an email field. */
export interface WebchatEmailInput {
  type: "WebchatEmailInput";
}

/** Web chat: a phone number field. */
export interface WebchatPhoneNumberInput {
  type: "WebchatPhoneNumberInput";
}

/**
 * Web chat: asks the person to phone in and keeps the chat open while they do. Pair it with
 * `conversation.expectContacts(...)` so their call joins this conversation.
 */
export interface WebchatCallInInput {
  type: "WebchatCallInInput";
  /** The number to call; leave out to use the bot's own voice line. */
  numberToCall?: string | undefined;
  /** Shown beside the number. */
  instructions?: string | undefined;
}

/** One kind of answer a question accepts. */
export type AllowedInput =
  | NumericInput
  | StringInput
  | YesNoInput
  | DTMFInput
  | OtherInputs
  | NLPInput
  | WebchatYesNoInput
  | WebchatSelectionInput
  | WebchatDateInput
  | WebchatTimeInput
  | WebchatEmailInput
  | WebchatPhoneNumberInput
  | WebchatCallInInput;

/**
 * Listens in the background on a call while other things happen, and sends a ListenerTriggered event
 * when a trigger matches. A listener lives until stopped, until it fires with `stopOnTrigger` set, or
 * until the connection ends.
 */
export interface BackgroundListener extends ConnectionActionBase {
  type: "BackgroundListener";
  /** The language of the speech to recognize; defaults to the conversation's language. */
  languageCode?: string | undefined;
  /** What to listen for. */
  triggers: Trigger[];
  /** Stop listening once a trigger fires. */
  stopOnTrigger?: boolean | undefined;
  /** Cut short whatever is running on the connection when a trigger fires. Defaults to true. */
  interruptCurrentStep?: boolean | undefined;
}

/** Stops one background listener by name, or all of them when no name is given. */
export interface StopListener extends ConnectionActionBase {
  type: "StopListener";
  /** The listener to stop; leave out to stop them all. */
  listenerName?: string | undefined;
}

/** Fires when any of the keywords is heard as a whole word or phrase. */
export interface KeywordTrigger {
  type: "KeywordTrigger";
  /** The trigger's name; it comes back on the event. */
  name: string;
  /** The words or phrases to listen for. */
  keywords: string[];
}

/** Fires when the person presses the phone key. */
export interface KeyTrigger {
  type: "KeyTrigger";
  /** The trigger's name; it comes back on the event. */
  name: string;
  /** The phone key to wait for. */
  key: string;
}

/** What a background listener waits for. */
export type Trigger = KeywordTrigger | KeyTrigger;

/**
 * Calls a second party while the original caller stays with the bot. A ConnectionMade or
 * ConnectionMissed event follows; bridge the two with a {@link Connect} action.
 */
export interface DialConnection extends ActionBase {
  type: "DialConnection";
  /** The number to call. */
  to: string;
  /** Show the original caller's number as the caller ID instead of the bot's. */
  presentCallerNumber?: boolean | undefined;
  /** How long to ring; keep it short enough to stay out of voicemail. Defaults to 30. */
  timeoutSeconds?: number | undefined;
  /** Check whether a person or a machine answered before reporting the call as made. Defaults to true. */
  detectAnsweringMachine?: boolean | undefined;
}

/**
 * Rings every available agent holding a skill and takes the first to answer. Name the skill by id or
 * by name. A ConnectionMade or ConnectionMissed event follows, or the queue events when `useQueue` is
 * set and the skill has a queue.
 */
export interface DialSkill extends ActionBase {
  type: "DialSkill";
  /** The skill's id. */
  skillId?: string | undefined;
  /** The skill's name, matched without regard to case. Ignored when the id is set. */
  skillName?: string | undefined;
  /** How long to ring. Defaults to 30. */
  timeoutSeconds?: number | undefined;
  /** Show the original caller's number to the agent instead of the bot's. Defaults to true. */
  presentCallerNumber?: boolean | undefined;
  /** Have the caller wait in the skill's queue when it has one. */
  useQueue?: boolean | undefined;
}

/**
 * Puts the caller through to someone in one request. BotRunner rings them, plays the caller a ring
 * while it does, joins the two when someone answers, and sends a single ConnectCallFinished event
 * saying how it went. No Ready, ConnectionMade or ConnectionsJoined event arrives while it runs, and
 * once the two are joined either of them hanging up ends the conversation. Ring a skill by name or
 * id, or one destination with `to`.
 */
export interface ConnectCall extends ActionBase {
  type: "ConnectCall";
  /** The skill's id. */
  skillId?: string | undefined;
  /** The skill to ring, matched without regard to case. Ignored when the id is set. */
  skillName?: string | undefined;
  /**
   * One destination, when no skill is named: an agent (`ConnectCall.agent`), one of the account's
   * locations (`ConnectCall.location`), or a phone number. An agent sees the caller's number; a
   * location or a number sees the number the caller dialed.
   */
  to?: string | undefined;
  /** How long to ring. An agent's app can take 15 seconds to wake before it rings. Defaults to 30. */
  timeoutSeconds?: number | undefined;
  /**
   * What to say to whoever answers after the caller has hung up. Left unset, a caller hanging up
   * stops the ring. Set, the ring carries on: whoever answers hears this and is hung up on, and
   * only then does ConnectCallFinished arrive, as `CallerHungUp`.
   */
  politeHangup?: string | undefined;
}

/** Builds the `to` of a {@link ConnectCall} that rings one agent or one location. */
export const ConnectCall = {
  /** The `to` that rings one agent's app, whatever their presence says. */
  agent(agentId: string): string {
    return `agent/${agentId}`;
  },

  /** The `to` that calls one of the account's locations at its verified number. */
  location(locationId: string): string {
    return `location/${locationId}`;
  },
} as const;

/**
 * Calls the person the bot is already talking to on another channel, such as from a web chat. An
 * OutboundCallStarted or ConnectionMissed event follows. Outbound calling must be enabled for the
 * application.
 */
export interface OutboundDial extends ConnectionActionBase {
  type: "OutboundDial";
  /** The number to call, in E.164 form. */
  to: string;
  /** The caller ID: one of the bot's own voice numbers, in E.164 form. */
  from: string;
  /** How long to ring. Defaults to 30. */
  timeoutSeconds?: number | undefined;
  /** Check whether a person or a machine answered. Defaults to true. */
  detectAnsweringMachine?: boolean | undefined;
}

/** Bridges the conversation's two connections so the people on them can talk. */
export interface Connect extends ActionBase {
  type: "Connect";
  /** A plain transfer by default; use a {@link TranslationStrategy} for live translation. */
  strategy?: ConversationStrategy | undefined;
  /** What happens when one side hangs up. Defaults to `EndOnHangup`. */
  onHangup?: CloseStrategy | undefined;
}

/** The two people hear each other directly. */
export interface TransferStrategy {
  type: "TransferStrategy";
}

/**
 * Each person hears the other translated into their own language, with the original voice kept
 * quietly underneath. Phone calls only.
 */
export interface TranslationStrategy {
  type: "TranslationStrategy";
  /** The caller's language; defaults to the conversation's language. */
  userLanguage?: string | undefined;
  /** The agent's language. */
  agentLanguage: string;
  /** The voice that speaks to the caller; defaults by language. */
  userVoice?: string | undefined;
  /** The voice that speaks to the agent; defaults by language. */
  agentVoice?: string | undefined;
  /** How loud the original voice is under the translation, from 0 (muted) to 1. Defaults to 0.2. */
  originalVoiceLevel?: number | undefined;
  /** Also send an UtteranceTranslated event for every relayed utterance. */
  reportUtterances?: boolean | undefined;
  /** Translate once this many words have been heard instead of waiting for a pause; zero waits. Defaults to 14. */
  maxWordsPerBatch?: number | undefined;
  /** Set when the call may involve sensitive information. */
  sensitive?: boolean | undefined;
}

/** How two bridged connections talk to each other. */
export type ConversationStrategy = TransferStrategy | TranslationStrategy;

/** Hangs up one connection and keeps the conversation going on the other. */
export interface CloseConnection extends ConnectionActionBase {
  type: "CloseConnection";
}

/**
 * Hands the caller to another of your bots and ends this bot's part in the call. A TransferStarted
 * event follows, or ConnectionMissed when the other bot could not be reached. Phone calls only.
 */
export interface TransferToBot extends ActionBase {
  type: "TransferToBot";
  /** The application id of the bot to hand the caller to. */
  applicationId: string;
  /** Why, in a few words; the other bot sees it. */
  reason?: string | undefined;
  /** How long to wait for the other bot. Defaults to 20. */
  timeoutSeconds?: number | undefined;
}

/**
 * Puts the caller in a call queue and holds them there. QueueEntered follows straight away, QueueUpdate
 * on your cadence, then QueueConnected when an agent answers or QueueLeft when the wait ends without
 * one. Play hold audio or say something on each update.
 */
export interface EnterQueue extends ActionBase {
  type: "EnterQueue";
  /** The queue to wait in. */
  queueId: string;
  /** Seconds between QueueUpdate events; zero for none. Defaults to 60. */
  updateEverySeconds?: number | undefined;
  /** Leave the queue once nobody has been on shift to serve it for this many seconds. Defaults to 60. */
  giveUpWhenNobodyOnShiftSeconds?: number | undefined;
  /** What happens when one side hangs up after the agent is connected. Defaults to `EndOnHangup`. */
  closeStrategy?: CloseStrategy | undefined;
  /**
   * Let BotRunner offer the caller a callback itself when the queue has one to offer, and handle the
   * whole exchange. You then only hear about it through a QueueCallbackScheduled event.
   */
  offerCallback?: boolean | undefined;
  /** Rewords BotRunner's callback offer; only used with `offerCallback`. */
  callbackPrompts?: CallbackPrompts | undefined;
}

/**
 * The wording of BotRunner's own callback offer. Members left out keep the defaults. `{minutes}` is
 * replaced with the estimated wait and `{number}` with the callback number.
 */
export interface CallbackPrompts {
  /** Asks whether the caller would like a callback. */
  offer?: string | undefined;
  /** Asks whether the number they are calling from is the right one. */
  confirmNumber?: string | undefined;
  /** Asks which number to call back. */
  enterNumber?: string | undefined;
  /** Said before hanging up once the callback is scheduled. */
  scheduled?: string | undefined;
  /** Said after a no or no usable answer. */
  stayOnTheLine?: string | undefined;
  /** Said when a callback turns out not to be available. */
  unavailable?: string | undefined;
  /** Said when the person answers the callback. */
  connecting?: string | undefined;
}

/** Takes the caller out of the queue they are waiting in; a QueueLeft event follows. */
export interface LeaveQueue extends ActionBase {
  type: "LeaveQueue";
}

/**
 * Asks the queue to call the person back instead of holding. Only valid after the queue offered it.
 * A QueueCallbackScheduled or QueueCallbackRefused event follows.
 */
export interface RequestCallback extends ActionBase {
  type: "RequestCallback";
  /** The number to call back; leave out to use the number the caller is on. */
  number?: string | undefined;
}

/**
 * One thing for BotRunner to do. Actions run in the order you add them. Every action has a name;
 * it comes back as `conversation.lastAction` so you know where the conversation is.
 */
export type BotAction =
  | Talk
  | AskQuestion
  | AskAudio
  | PlayAudio
  | SendDTMF
  | SendSMS
  | ClearAudio
  | CloseChannel
  | EndConversation
  | RecordMessage
  | NLPAnalysis
  | LLMChat
  | LLMOnePass
  | LLMToolResults
  | BackgroundListener
  | StopListener
  | DialConnection
  | DialSkill
  | ConnectCall
  | OutboundDial
  | Connect
  | CloseConnection
  | TransferToBot
  | EnterQueue
  | LeaveQueue
  | RequestCallback;
