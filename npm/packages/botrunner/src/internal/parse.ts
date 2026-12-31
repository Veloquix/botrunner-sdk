import type { AnswerBase, BotEvent, EventBase, EventType, KnownEvent, LLMOutcome, NLPConfidence } from "../events.js";
import type {
  Channels,
  ChatChannel,
  Connection,
  CustomerHistory,
  PhoneChannel,
  SMSChannel,
  TranscriptLine,
} from "../models.js";
import {
  answerers,
  channelTypes,
  connectCallOutcomes,
  invalidReasons,
  missedReasons,
  queueCallbackRefusals,
  queueLeftReasons,
  speakers,
  validationFailures,
} from "./enums.js";
import { Reader } from "./reader.js";
import { WellKnown } from "./wellKnown.js";

/** A variable as BotRunner sends and receives it. */
export interface WireVariable {
  value: string;
  isSensitive: boolean;
  availableToAgent: boolean;
}

/** The body of a webhook call from BotRunner. */
export interface WebhookRequest {
  conversationId: string;
  connectionId: string;
  currentChannels: Channels | undefined;
  primaryConnection: Connection | undefined;
  secondaryConnection: Connection | undefined;
  variables: Map<string, WireVariable>;
  transcript: TranscriptLine[];
  isActive: boolean;
  tags: string[];
  lastAction: string | undefined;
  state: BotEvent;
  botRunnerUrl: string | undefined;
  secretNames: string[];
  secretKey: string | undefined;
  files: string[];
  customerHistory: CustomerHistory | undefined;
}

export function parseRequest(body: Record<string, unknown>): WebhookRequest {
  const reader = new Reader(body);

  const variables = new Map<string, WireVariable>();
  for (const [name, value] of reader.entries("variables")) {
    const variable = Reader.of(value);
    const text = variable?.string("value");
    if (variable && text !== undefined) {
      variables.set(name, {
        value: text,
        isSensitive: variable.boolean("isSensitive"),
        availableToAgent: variable.boolean("availableToAgent"),
      });
    }
  }

  return {
    conversationId: reader.id("conversationId"),
    connectionId: reader.id("connectionId"),
    currentChannels: optional(reader.object("currentChannels"), parseChannels),
    primaryConnection: optional(reader.object("primaryConnection"), parseConnection),
    secondaryConnection: optional(reader.object("secondaryConnection"), parseConnection),
    variables,
    transcript: reader.objects("transcript").map(parseTranscriptLine),
    isActive: reader.boolean("isActive"),
    tags: reader.strings("tags"),
    lastAction: reader.string("lastAction"),
    state: parseEvent(reader.value("state")),
    botRunnerUrl: reader.string("botRunnerUrl"),
    secretNames: reader.strings("secretNames"),
    secretKey: reader.string("secretKey"),
    files: reader.strings("files"),
    customerHistory: optional(reader.object("customerHistory"), parseCustomerHistory),
  };
}

/**
 * Reads the event BotRunner sent into its own shape. A type this SDK does not know becomes an
 * unknown event so that a newer BotRunner never breaks an older bot.
 */
export function parseEvent(value: unknown): BotEvent {
  const reader = new Reader(value);
  const name = reader.string("type");
  const base: Omit<EventBase, "type"> = { connectionId: reader.id("connectionId") };
  const channel = reader.optionalEnum("channel", channelTypes);
  if (channel !== undefined) {
    base.channel = channel;
  }

  const type = name === undefined ? undefined : eventTypes.get(name.toLowerCase());
  return type === undefined
    ? { ...base, type: "Unknown", name: name ?? "", raw: value }
    : parseKnownEvent(type, base, reader);
}

function parseKnownEvent(type: EventType, base: Omit<EventBase, "type">, r: Reader): KnownEvent {
  switch (type) {
    case "NumericAnswerReceived":
      return { ...answer(base, r), type, value: r.number("value") };
    case "StringAnswerReceived":
      return compact({ ...answer(base, r), type, value: r.string("value") });
    case "YesNoAnswerReceived":
      return { ...answer(base, r), type, value: r.boolean("value") };
    case "DTMFAnswerReceived":
      return compact({ ...answer(base, r), type, key: r.string("key") });
    case "NLPAnswerReceived":
      return compact({
        ...answer(base, r),
        type,
        judgment: r.string("judgment"),
        reply: r.string("answer"),
        intent: r.string("intent"),
        entities: r.record("entities"),
        confidence: optional(r.object("confidence"), parseConfidence),
      });
    case "UserNeedsTime":
    case "UserIsReady":
    case "UserWantsHelp":
    case "UserDoesntKnow":
      return { ...answer(base, r), type };
    case "InvalidAnswerReceived":
      return compact({
        ...base,
        type,
        questionName: r.string("questionName"),
        rawText: r.string("rawText"),
        reason: r.enum("invalidType", invalidReasons),
        timestamp: r.date("timestamp"),
      });
    case "CallReceived":
      return compact({
        ...base,
        type,
        mayBeJunk: r.boolean("mayBeJunk"),
        SIPHeaders: r.record("sipHeaders"),
        transferredFrom: optional(r.object("transferredFrom"), (origin) =>
          compact({
            applicationId: origin.id("applicationId"),
            conversationId: origin.id("conversationId"),
            reason: origin.string("reason"),
            callerName: origin.string("callerName"),
          }),
        ),
      });
    case "OutboundCallStarted":
    case "ConnectionMade":
      return { ...base, type, answerer: r.enum("answerer", answerers) };
    case "SMSReceived":
    case "MessageReceived":
      return compact({ ...base, type, text: r.string("text") });
    case "Ready":
    case "NoAudioDetected":
    case "ChannelClosed":
    case "ConnectionClosed":
    case "ConnectionsJoined":
      return { ...base, type };
    case "Stalled":
      return { ...base, type, idleForSeconds: r.number("idleForSeconds"), maxIdleSeconds: r.number("maxIdleSeconds") };
    case "SystemFailure":
      return compact({ ...base, type, message: r.string("message") });
    case "ConversationEnded":
      return compact({
        ...base,
        type,
        byUser: r.boolean("byUser"),
        parkedUntil: r.optionalDate("parkedUntil"),
        transferredTo: r.string("transferredTo"),
      });
    case "ConversationAbandoned":
      return {
        ...base,
        type,
        lastInteraction: r.date("lastInteraction"),
        idleForSeconds: r.number("idleForSeconds"),
      };
    case "ConversationResumed":
      return compact({
        ...base,
        type,
        text: r.string("text"),
        endedAt: r.date("endedAt"),
        parkedForSeconds: r.number("parkedForSeconds"),
      });
    case "UserDisconnected":
      return {
        ...base,
        type,
        disconnectedAt: r.date("disconnectedAt"),
        disconnectedForSeconds: r.number("disconnectedForSeconds"),
      };
    case "UserReconnected":
      return {
        ...base,
        type,
        disconnectedAt: r.date("disconnectedAt"),
        reconnectedAt: r.date("reconnectedAt"),
        disconnectedForSeconds: r.number("disconnectedForSeconds"),
      };
    case "MessageRecorded":
      return compact({
        ...base,
        type,
        voicemailId: r.id("voicemailId"),
        seconds: r.number("seconds"),
        transcript: r.string("transcript"),
      });
    case "ConnectionMissed":
      return { ...base, type, reason: r.enum("reason", missedReasons) };
    case "ConnectCallFinished":
      return { ...base, type, outcome: r.enum("outcome", connectCallOutcomes) };
    case "TransferStarted":
      return { ...base, type, applicationId: r.id("applicationId"), bridged: r.boolean("bridged") };
    case "ListenerTriggered":
      return compact({
        ...base,
        type,
        listenerName: r.string("listenerName"),
        triggerName: r.string("triggerName"),
        keyword: r.string("keyword"),
        key: r.string("key"),
        text: r.string("text"),
        interruptedStep: r.boolean("interruptedStep"),
      });
    case "ListenerStopped":
      return compact({
        ...base,
        type,
        listenerName: r.string("listenerName"),
        reason: r.string("reason"),
        failed: r.boolean("failed"),
      });
    case "UtteranceTranslated":
      return compact({
        ...base,
        type,
        sourceLanguage: r.string("sourceLanguage"),
        targetLanguage: r.string("targetLanguage"),
        text: r.string("text"),
        translation: r.string("translation"),
      });
    case "TranslationStopped":
      return compact({ ...base, type, reason: r.string("reason") });
    case "QueueEntered":
      return {
        ...base,
        type,
        queueId: r.id("queueId"),
        entryId: r.id("entryId"),
        position: r.number("position"),
        estimatedWaitSeconds: r.number("estimatedWaitSeconds"),
        noAgents: r.boolean("noAgents"),
        callbackOffered: r.boolean("callbackOffered"),
      };
    case "QueueUpdate":
      return {
        ...base,
        type,
        queueId: r.id("queueId"),
        position: r.number("position"),
        estimatedWaitSeconds: r.number("estimatedWaitSeconds"),
        noAgents: r.boolean("noAgents"),
        callbackOffered: r.boolean("callbackOffered"),
      };
    case "QueueCallbackScheduled":
      return compact({
        ...base,
        type,
        queueId: r.id("queueId"),
        entryId: r.id("entryId"),
        number: r.string("number"),
        position: r.number("position"),
        estimatedWaitSeconds: r.number("estimatedWaitSeconds"),
        offeredByBotRunner: r.boolean("offeredByBotRunner"),
      });
    case "QueueCallbackRefused":
      return compact({
        ...base,
        type,
        queueId: r.id("queueId"),
        reason: r.enum("reason", queueCallbackRefusals),
        detail: r.string("detail"),
      });
    case "QueueCallbackAnswered":
      return { ...base, type, queueId: r.id("queueId"), entryId: r.id("entryId"), attempt: r.number("attempt") };
    case "QueueConnected":
      return { ...base, type, queueId: r.id("queueId"), agentId: r.id("agentId") };
    case "QueueLeft":
      return compact({
        ...base,
        type,
        queueId: r.id("queueId"),
        reason: r.enum("reason", queueLeftReasons),
        detail: r.string("detail"),
      });
    case "LLMComplete":
      return compact({
        ...base,
        type,
        chatName: r.string("chatName"),
        outcome: optional(r.object("outcome"), parseOutcome),
        transcript: r.objects("transcript").map(parseTranscriptLine),
      });
    case "LLMToolCalls":
      return compact({
        ...base,
        type,
        chatName: r.string("chatName"),
        calls: r.objects("calls").map((call) => compact({ name: call.string("name"), parameters: call.record("parameters") })),
      });
    case "NLPAnalysisComplete":
      return compact({
        ...base,
        type,
        name: r.string("name"),
        judgment: r.string("judgment"),
        reply: r.string("answer"),
        intent: r.string("intent"),
        entities: r.record("entities"),
        confidence: optional(r.object("confidence"), parseConfidence),
        error: r.string("error"),
      });
  }
}

const knownTypes: Record<EventType, true> = {
  NumericAnswerReceived: true,
  StringAnswerReceived: true,
  YesNoAnswerReceived: true,
  DTMFAnswerReceived: true,
  NLPAnswerReceived: true,
  UserNeedsTime: true,
  UserIsReady: true,
  UserWantsHelp: true,
  UserDoesntKnow: true,
  InvalidAnswerReceived: true,
  CallReceived: true,
  OutboundCallStarted: true,
  SMSReceived: true,
  MessageReceived: true,
  Ready: true,
  Stalled: true,
  NoAudioDetected: true,
  SystemFailure: true,
  ChannelClosed: true,
  ConversationEnded: true,
  ConversationAbandoned: true,
  ConversationResumed: true,
  UserDisconnected: true,
  UserReconnected: true,
  MessageRecorded: true,
  ConnectionMissed: true,
  ConnectionMade: true,
  ConnectionClosed: true,
  ConnectionsJoined: true,
  ConnectCallFinished: true,
  TransferStarted: true,
  ListenerTriggered: true,
  ListenerStopped: true,
  UtteranceTranslated: true,
  TranslationStopped: true,
  QueueEntered: true,
  QueueUpdate: true,
  QueueCallbackScheduled: true,
  QueueCallbackRefused: true,
  QueueCallbackAnswered: true,
  QueueConnected: true,
  QueueLeft: true,
  LLMComplete: true,
  LLMToolCalls: true,
  NLPAnalysisComplete: true,
};

// Event types are matched without regard to case.
const eventTypes = new Map(
  (Object.keys(knownTypes) as EventType[]).map((type) => [type.toLowerCase(), type] as const),
);

function answer(base: Omit<EventBase, "type">, r: Reader): Omit<AnswerBase, "type"> {
  return compact({
    ...base,
    questionName: r.string("questionName"),
    rawText: r.string("rawText"),
    validationFailures: r.enums("validationFailures", validationFailures),
    usedKeypad: r.boolean("usedDTMF"),
    timestamp: r.date("timestamp"),
  });
}

function parseConfidence(r: Reader): NLPConfidence {
  return compact({ intent: r.string("intent"), entities: r.string("entities"), answer: r.string("answer") });
}

function parseOutcome(r: Reader): LLMOutcome {
  const code = r.string("code");
  const values: Record<string, string> = {};
  for (const pair of r.objects("kvPs")) {
    const key = pair.string("key");
    const value = pair.string("value");
    if (key !== undefined && value !== undefined) {
      values[key] = value;
    }
  }

  return compact({
    code,
    text: r.string("data"),
    JSON: r.string("json"),
    values,
    isFailure: code === WellKnown.LLMFailureCode,
  });
}

function parseConnection(r: Reader): Connection {
  return { id: r.id("id"), channels: optional(r.object("channels"), parseChannels) ?? {} };
}

function parseChannels(r: Reader): Channels {
  return compact({
    phone: optional(r.object("phone"), parsePhone),
    SMS: optional(r.object("sms"), parseSMS),
    chat: optional(r.object("chat"), parseChat),
  });
}

function parsePhone(r: Reader): PhoneChannel {
  return compact({
    userNumber: r.string("userNumber"),
    botNumber: r.string("botNumber"),
    isOutbound: r.boolean("isOutbound"),
    mayBeJunk: r.boolean("mayBeJunk"),
    channelStarted: r.date("channelStarted"),
    channelEnded: r.optionalDate("channelEnded"),
  });
}

function parseSMS(r: Reader): SMSChannel {
  return compact({
    userNumber: r.string("userNumber"),
    botNumber: r.string("botNumber"),
    isOutbound: r.boolean("isOutbound"),
    channelStarted: r.date("channelStarted"),
    channelEnded: r.optionalDate("channelEnded"),
  });
}

function parseChat(r: Reader): ChatChannel {
  return compact({
    origin: r.string("origin"),
    channelStarted: r.date("channelStarted"),
    channelEnded: r.optionalDate("channelEnded"),
  });
}

function parseTranscriptLine(r: Reader): TranscriptLine {
  return compact({
    connectionId: r.id("connectionId"),
    channelType: r.enum("channelType", channelTypes),
    action: r.string("action"),
    languageCode: r.string("languageCode"),
    text: r.string("text"),
    parseInfo: r.string("parseInfo"),
    speaker: r.enum("speaker", speakers),
    timestamp: r.date("timestamp"),
    chat: r.string("chat"),
  });
}

function parseCustomerHistory(r: Reader): CustomerHistory {
  return compact({
    customer: optional(r.object("customer"), (customer) =>
      compact({
        id: customer.number("id"),
        name: customer.string("name"),
        customIdentifier: customer.string("customIdentifier"),
        phoneNumber: customer.string("phoneNumber"),
        email: customer.string("email"),
        textingAllowed: customer.boolean("textingAllowed"),
      }),
    ),
    conversations: r.objects("conversations").map((past) =>
      compact({
        conversationId: past.id("conversationId"),
        applicationId: past.id("applicationId"),
        channels: past.strings("channels"),
        started: past.date("started"),
        ended: past.optionalDate("ended"),
        summary: past.string("summary"),
        clientDetails: past.string("clientDetails"),
      }),
    ),
  });
}

function optional<T>(reader: Reader | undefined, parse: (reader: Reader) => T): T | undefined {
  return reader ? parse(reader) : undefined;
}

/** A member that was not sent is left out, not set to `undefined`. */
type Compact<T> = { [K in keyof T as undefined extends T[K] ? never : K]: T[K] } & {
  [K in keyof T as undefined extends T[K] ? K : never]?: Exclude<T[K], undefined>;
};

function compact<T extends object>(value: T): Compact<T> {
  for (const key of Object.keys(value) as (keyof T)[]) {
    if (value[key] === undefined) {
      delete value[key];
    }
  }

  return value as unknown as Compact<T>;
}
