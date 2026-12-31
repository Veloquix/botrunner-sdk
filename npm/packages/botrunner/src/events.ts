import type {
  Answerer,
  ChannelType,
  ConnectCallOutcome,
  InvalidReason,
  MissedReason,
  QueueCallbackRefusal,
  QueueLeftReason,
  ValidationFailure,
} from "./enums.js";
import type { TranscriptLine } from "./models.js";

/** What every event carries. */
export interface EventBase {
  /** BotRunner's name for the event, e.g. `CallReceived`; `Unknown` for one this SDK does not know. */
  type: string;
  /** The connection the event happened on; the all-zero id when it is not tied to one. */
  connectionId: string;
  /** The channel the event happened on, when it is tied to one. */
  channel?: ChannelType;
}

/** What every answer to a question carries. The event's type says how the answer was read. */
export interface AnswerBase extends EventBase {
  /** The name of the question this answers. */
  questionName?: string;
  /** What the person said or typed, before interpretation. */
  rawText?: string;
  /** Rules the answer broke; empty when it is fully valid. */
  validationFailures: ValidationFailure[];
  /** True when the answer was keyed on the phone keypad rather than spoken. */
  usedKeypad: boolean;
  /** When the answer was given. */
  timestamp: Date;
}

/** A number was given. */
export interface NumericAnswerReceived extends AnswerBase {
  type: "NumericAnswerReceived";
  /** The number. */
  value: number;
}

/** Free text was given. */
export interface StringAnswerReceived extends AnswerBase {
  type: "StringAnswerReceived";
  /** The text. */
  value?: string;
}

/** A yes or a no was given. */
export interface YesNoAnswerReceived extends AnswerBase {
  type: "YesNoAnswerReceived";
  /** True for yes. */
  value: boolean;
}

/** A menu option was chosen, by key or by saying one of its keywords. */
export interface DTMFAnswerReceived extends AnswerBase {
  type: "DTMFAnswerReceived";
  /** The chosen option's key. */
  key?: string;
}

/** The answer as interpreted by natural-language understanding. */
export interface NLPAnswerReceived extends AnswerBase {
  type: "NLPAnswerReceived";
  /** Notes on how the answer was read. */
  judgment?: string;
  /** The reply to the instructions you gave. */
  reply?: string;
  /** One of the intents you offered, or "none". */
  intent?: string;
  /** Extracted values by entity name; nested values are JSON text. */
  entities: Record<string, string>;
  /** How confident the reading is. */
  confidence?: NLPConfidence;
}

/** Self-reported confidence; each member is "complete", "high", "medium", or "not". */
export interface NLPConfidence {
  /** Confidence in the intent. */
  intent?: string;
  /** Confidence in the entities. */
  entities?: string;
  /** Confidence in the reply. */
  answer?: string;
}

/** The person asked for a moment before answering. */
export interface UserNeedsTime extends AnswerBase {
  type: "UserNeedsTime";
}

/** The person is back after asking for a moment. */
export interface UserIsReady extends AnswerBase {
  type: "UserIsReady";
}

/** The person asked for help with the question. */
export interface UserWantsHelp extends AnswerBase {
  type: "UserWantsHelp";
}

/** The person said they do not know the answer. */
export interface UserDoesntKnow extends AnswerBase {
  type: "UserDoesntKnow";
}

/** The question got no usable answer; see `reason`. */
export interface InvalidAnswerReceived extends EventBase {
  type: "InvalidAnswerReceived";
  /** The name of the question. */
  questionName?: string;
  /** What the person said or typed, if anything. */
  rawText?: string;
  /** Why the answer could not be used. */
  reason: InvalidReason;
  /** When the question gave up. */
  timestamp: Date;
}

/** A phone call arrived. Usually the first event of a conversation. */
export interface CallReceived extends EventBase {
  type: "CallReceived";
  /** True when the call looks like spam or an autodialer. */
  mayBeJunk: boolean;
  /** The call's SIP headers. */
  SIPHeaders: Record<string, string>;
  /** Set when another bot handed this caller over. */
  transferredFrom?: BotTransferOrigin;
}

/** Where a transferred caller came from. */
export interface BotTransferOrigin {
  /** The application id of the bot that handed the caller over. */
  applicationId: string;
  /** The conversation the caller was in. */
  conversationId: string;
  /** The handing-off bot's reason, in its words. */
  reason?: string;
  /** The caller's name, when the other bot knew it. */
  callerName?: string;
}

/** A call the bot placed to the user was answered; the phone channel is live. */
export interface OutboundCallStarted extends EventBase {
  type: "OutboundCallStarted";
  /** Who picked up. */
  answerer: Answerer;
}

/** A text message arrived that is not the answer to an open question. */
export interface SMSReceived extends EventBase {
  type: "SMSReceived";
  /** The message. */
  text?: string;
}

/**
 * The person wrote on a channel the bot was not asking anything on. The channel is now part of the
 * conversation, so the bot can reply there.
 */
export interface MessageReceived extends EventBase {
  type: "MessageReceived";
  /** The message. */
  text?: string;
}

/** Everything you sent has finished and nothing is waiting on the person. */
export interface Ready extends EventBase {
  type: "Ready";
}

/**
 * A live phone call has nothing left to do. Reply with actions and the call continues; reply with none
 * and BotRunner apologizes to the caller and hangs up.
 */
export interface Stalled extends EventBase {
  type: "Stalled";
  /** How long the call has had nothing to do. */
  idleForSeconds: number;
  /** How long it may stay that way. */
  maxIdleSeconds: number;
}

/** No audio was heard in the first seconds of the call; possibly an autodialer. */
export interface NoAudioDetected extends EventBase {
  type: "NoAudioDetected";
}

/**
 * BotRunner hit a failure and the conversation is about to end. Reply with a goodbye to have it played
 * first; reply with nothing and the caller hears a stock apology.
 */
export interface SystemFailure extends EventBase {
  type: "SystemFailure";
  /** What went wrong. */
  message?: string;
}

/** One channel of the conversation closed; others may still be open. */
export interface ChannelClosed extends EventBase {
  type: "ChannelClosed";
}

/** The conversation was brought to a close. Nothing more can be sent. */
export interface ConversationEnded extends EventBase {
  type: "ConversationEnded";
  /** True when the person ended it (hung up, closed the chat). */
  byUser: boolean;
  /** When the conversation is parked: until this time the same person can resume it. */
  parkedUntil?: Date;
  /** Set when it ended because the caller was handed to this other bot. */
  transferredTo?: string;
}

/** The person went quiet for too long and BotRunner closed the conversation. */
export interface ConversationAbandoned extends EventBase {
  type: "ConversationAbandoned";
  /** When the person last did anything. */
  lastInteraction: Date;
  /** How long ago that was. */
  idleForSeconds: number;
}

/**
 * A parked conversation is live again: the same person got back in touch. Variables, tags and the
 * transcript are intact. Nothing is asked yet, so respond as you would to a new call or message.
 */
export interface ConversationResumed extends EventBase {
  type: "ConversationResumed";
  /** What they sent; empty for a call. */
  text?: string;
  /** When the conversation had ended. */
  endedAt: Date;
  /** How long it was parked. */
  parkedForSeconds: number;
}

/**
 * Web chat: the person's browser has been gone for a while. The conversation is still running; reply
 * with nothing to wait for them, or end it.
 */
export interface UserDisconnected extends EventBase {
  type: "UserDisconnected";
  /** When the browser went away. */
  disconnectedAt: Date;
  /** How long it has been gone. */
  disconnectedForSeconds: number;
}

/** Web chat: the person came back after a UserDisconnected event. */
export interface UserReconnected extends EventBase {
  type: "UserReconnected";
  /** When the browser went away. */
  disconnectedAt: Date;
  /** When it came back. */
  reconnectedAt: Date;
  /** How long it was gone. */
  disconnectedForSeconds: number;
}

/** A voicemail finished recording while the caller was still on the line. */
export interface MessageRecorded extends EventBase {
  type: "MessageRecorded";
  /** The voicemail's id. */
  voicemailId: string;
  /** How long the recording is. */
  seconds: number;
  /** What was said, as best it could be read; may be empty. */
  transcript?: string;
}

/** A call the bot placed did not connect. The original caller is still with the bot. */
export interface ConnectionMissed extends EventBase {
  type: "ConnectionMissed";
  /** Why the call did not connect. */
  reason: MissedReason;
}

/** A second party the bot dialed has answered. Bridge them with a Connect action. */
export interface ConnectionMade extends EventBase {
  type: "ConnectionMade";
  /** Who picked up. */
  answerer: Answerer;
}

/** One side of the conversation hung up while the conversation was kept alive. */
export interface ConnectionClosed extends EventBase {
  type: "ConnectionClosed";
}

/** The two connections are now bridged and can hear each other. */
export interface ConnectionsJoined extends EventBase {
  type: "ConnectionsJoined";
}

/**
 * How a ConnectCall went. It is the only event the request produces, and it arrives once BotRunner
 * has nothing left to do for it. `connectionId` is the connection of whoever answered when the
 * outcome is `Connected`, and the all-zero id otherwise.
 */
export interface ConnectCallFinished extends EventBase {
  type: "ConnectCallFinished";
  /** How it went. */
  outcome: ConnectCallOutcome;
}

/**
 * The caller is on their way to another bot. Nothing more can be said on this call; a
 * ConversationEnded event follows.
 */
export interface TransferStarted extends EventBase {
  type: "TransferStarted";
  /** The application id of the bot the caller is going to. */
  applicationId: string;
  /** Whether the caller has been bridged to the other bot. */
  bridged: boolean;
}

/** A background listener heard one of its triggers. */
export interface ListenerTriggered extends EventBase {
  type: "ListenerTriggered";
  /** The listener that fired. */
  listenerName?: string;
  /** The trigger that matched. */
  triggerName?: string;
  /** The keyword that matched, for a keyword trigger. */
  keyword?: string;
  /** The key pressed, for a keypad trigger. */
  key?: string;
  /** What the person said around the trigger. */
  text?: string;
  /** True when the step that was running was cut short for this. */
  interruptedStep: boolean;
}

/** A background listener stopped on its own. */
export interface ListenerStopped extends EventBase {
  type: "ListenerStopped";
  /** The listener that stopped. */
  listenerName?: string;
  /** Why it stopped. */
  reason?: string;
  /** True when it stopped because of a failure. */
  failed: boolean;
}

/** One utterance relayed through live translation; sent only when you asked for them. */
export interface UtteranceTranslated extends EventBase {
  type: "UtteranceTranslated";
  /** The language that was spoken. */
  sourceLanguage?: string;
  /** The language it was translated into. */
  targetLanguage?: string;
  /** What was said. */
  text?: string;
  /** What the other person heard. */
  translation?: string;
}

/**
 * Live translation stopped for the person on this connection. Both people still hear each other's
 * own voice.
 */
export interface TranslationStopped extends EventBase {
  type: "TranslationStopped";
  /** Why it stopped. */
  reason?: string;
}

/** The caller is waiting in the queue. Start the hold audio. */
export interface QueueEntered extends EventBase {
  type: "QueueEntered";
  /** The queue. */
  queueId: string;
  /** The caller's entry in the queue. */
  entryId: string;
  /** Place in line, starting at 1. */
  position: number;
  /** Rounded up to the minute; 1200 means "more than 20 minutes". */
  estimatedWaitSeconds: number;
  /** Nobody who serves the queue is on shift right now. */
  noAgents: boolean;
  /** The queue would rather call this person back; offer it with a RequestCallback action. */
  callbackOffered: boolean;
}

/** Where the caller stands in the queue now. */
export interface QueueUpdate extends EventBase {
  type: "QueueUpdate";
  /** The queue. */
  queueId: string;
  /** Place in line, starting at 1. */
  position: number;
  /** Rounded up to the minute; 1200 means "more than 20 minutes". */
  estimatedWaitSeconds: number;
  /** Nobody who serves the queue is on shift right now. */
  noAgents: boolean;
  /** The queue would rather call this person back; offer it with a RequestCallback action. */
  callbackOffered: boolean;
}

/**
 * The person will be called back and keeps their place in line. Unless `offeredByBotRunner` is set,
 * say goodbye and end the call.
 */
export interface QueueCallbackScheduled extends EventBase {
  type: "QueueCallbackScheduled";
  /** The queue. */
  queueId: string;
  /** The caller's entry in the queue. */
  entryId: string;
  /** The number that will be rung. */
  number?: string;
  /** Place in line, starting at 1. */
  position: number;
  /** Rounded up to the minute; 1200 means "more than 20 minutes". */
  estimatedWaitSeconds: number;
  /** True when BotRunner made the offer itself and is already saying goodbye; send no actions. */
  offeredByBotRunner: boolean;
}

/** The callback was not scheduled; the caller is still holding. */
export interface QueueCallbackRefused extends EventBase {
  type: "QueueCallbackRefused";
  /** The queue. */
  queueId: string;
  /** Why the callback was refused. */
  reason: QueueCallbackRefusal;
  /** More about the reason, when there is more. */
  detail?: string;
}

/**
 * The person answered their callback and the conversation is live again. An agent is being found;
 * a QueueConnected or QueueLeft event follows.
 */
export interface QueueCallbackAnswered extends EventBase {
  type: "QueueCallbackAnswered";
  /** The queue. */
  queueId: string;
  /** The caller's entry in the queue. */
  entryId: string;
  /** Which callback attempt reached them, starting at 1. */
  attempt: number;
}

/** An agent answered and is talking to the caller. */
export interface QueueConnected extends EventBase {
  type: "QueueConnected";
  /** The queue. */
  queueId: string;
  /** The agent who answered. */
  agentId: string;
}

/** The wait ended without an agent. The caller is still on the line. */
export interface QueueLeft extends EventBase {
  type: "QueueLeft";
  /** The queue. */
  queueId: string;
  /** Why the wait ended. */
  reason: QueueLeftReason;
  /** More about the reason, when there is more. */
  detail?: string;
}

/** An LLM chat or one-pass run finished; see `outcome`. */
export interface LLMComplete extends EventBase {
  type: "LLMComplete";
  /** The chat that finished. */
  chatName?: string;
  /** How it finished. */
  outcome?: LLMOutcome;
  /** What was said during the chat. */
  transcript: TranscriptLine[];
}

/**
 * How an LLM chat finished: one of the outcome codes you declared, with whatever data that outcome
 * carries, or a failure.
 */
export interface LLMOutcome {
  /** The outcome's code. */
  code?: string;
  /** The text of a text outcome, or the reason for a failure. */
  text?: string;
  /** The JSON document of a JSON outcome. */
  JSON?: string;
  /** The named values of a values outcome; empty otherwise. */
  values: Record<string, string>;
  /** True when the model gave up or the chat could not be completed. */
  isFailure: boolean;
}

/**
 * The model wants your functions run before it continues. Run them and answer with an LLMToolResults
 * action naming the same chat; the chat is paused until you do.
 */
export interface LLMToolCalls extends EventBase {
  type: "LLMToolCalls";
  /** The chat that is waiting. */
  chatName?: string;
  /** The functions to run. */
  calls: ToolCall[];
}

/** One function the model wants run. */
export interface ToolCall {
  /** The function's name. */
  name?: string;
  /** The values the model chose, by parameter name. */
  parameters: Record<string, string>;
}

/** The result of an NLPAnalysis action. Members you did not ask for are `undefined`. */
export interface NLPAnalysisComplete extends EventBase {
  type: "NLPAnalysisComplete";
  /** The name of the analysis this answers. */
  name?: string;
  /** Notes on how the text was read. */
  judgment?: string;
  /** The reply to the instructions you gave. */
  reply?: string;
  /** One of the intents you offered, or "none". */
  intent?: string;
  /** Extracted values by entity name; nested values are JSON text. */
  entities: Record<string, string>;
  /** How confident the reading is. */
  confidence?: NLPConfidence;
  /** Set when the analysis could not run. */
  error?: string;
}

/** An event this version of the SDK does not know. Upgrade the SDK to handle it by type. */
export interface UnknownEvent extends EventBase {
  type: "Unknown";
  /** BotRunner's name for the event; empty when the request carried no event. */
  name: string;
  /** The event exactly as BotRunner sent it, as parsed JSON. */
  raw: unknown;
}

/** The person answered a question; the type says how the answer was read. */
export type Answer =
  | NumericAnswerReceived
  | StringAnswerReceived
  | YesNoAnswerReceived
  | DTMFAnswerReceived
  | NLPAnswerReceived
  | UserNeedsTime
  | UserIsReady
  | UserWantsHelp
  | UserDoesntKnow;

/** Every event this version of the SDK knows. Switch on `type` to tell them apart. */
export type KnownEvent =
  | Answer
  | InvalidAnswerReceived
  | CallReceived
  | OutboundCallStarted
  | SMSReceived
  | MessageReceived
  | Ready
  | Stalled
  | NoAudioDetected
  | SystemFailure
  | ChannelClosed
  | ConversationEnded
  | ConversationAbandoned
  | ConversationResumed
  | UserDisconnected
  | UserReconnected
  | MessageRecorded
  | ConnectionMissed
  | ConnectionMade
  | ConnectionClosed
  | ConnectionsJoined
  | ConnectCallFinished
  | TransferStarted
  | ListenerTriggered
  | ListenerStopped
  | UtteranceTranslated
  | TranslationStopped
  | QueueEntered
  | QueueUpdate
  | QueueCallbackScheduled
  | QueueCallbackRefused
  | QueueCallbackAnswered
  | QueueConnected
  | QueueLeft
  | LLMComplete
  | LLMToolCalls
  | NLPAnalysisComplete;

/** The `type` of every event this version of the SDK knows. */
export type EventType = KnownEvent["type"];

/** The event with the given `type`; `Unknown` gives the {@link UnknownEvent}. */
export type EventOf<T extends BotEvent["type"]> = Extract<BotEvent, { type: T }>;

/**
 * Something that happened in the conversation: the reason BotRunner is calling your bot. Switch on
 * `type` to decide what to do next; an event this SDK does not know has the type `Unknown`.
 */
export type BotEvent = KnownEvent | UnknownEvent;

const answerTypes: ReadonlySet<string> = new Set<Answer["type"]>([
  "NumericAnswerReceived",
  "StringAnswerReceived",
  "YesNoAnswerReceived",
  "DTMFAnswerReceived",
  "NLPAnswerReceived",
  "UserNeedsTime",
  "UserIsReady",
  "UserWantsHelp",
  "UserDoesntKnow",
]);

/** Tells an event this SDK knows from an {@link UnknownEvent}. */
export function isKnownEvent(event: BotEvent): event is KnownEvent {
  return event.type !== "Unknown";
}

/** Whether the event has one of the given types, narrowing it to their shapes. */
export function isEvent<T extends BotEvent["type"]>(event: BotEvent, ...types: T[]): event is EventOf<T> {
  return (types as string[]).includes(event.type);
}

/** Whether the event is the answer to a question, however it was read. */
export function isAnswer(event: BotEvent): event is Answer {
  return isKnownEvent(event) && answerTypes.has(event.type);
}
