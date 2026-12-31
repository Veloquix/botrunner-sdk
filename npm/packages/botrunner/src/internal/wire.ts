import { Buffer } from "node:buffer";
import type {
  AllowedInput,
  BotAction,
  ConversationStrategy,
  ExpectedOutcome,
  Field,
  NLPEntity,
  NLPIntent,
  OutcomeData,
  Prompt,
  QuestionBase,
  Replacement,
  TextTimeouts,
  Tool,
  Trigger,
  TypedField,
} from "../actions.js";
import { BotRunnerError } from "../errors.js";
import { WellKnown } from "./wellKnown.js";

/** A JSON object on its way to BotRunner. Members that are `undefined` are left out when it is written. */
export type Wire = Record<string, unknown>;

/** Rejects an action that is missing something BotRunner needs. */
export function checkAction(action: BotAction): void {
  const missing = missingPart(action);
  if (missing !== undefined) {
    throw new BotRunnerError(`The ${action.type} action '${action.name}' needs ${missing}.`);
  }
}

function missingPart(action: BotAction): string | undefined {
  // Plain JavaScript callers are not held to the types, so every required part is checked here.
  const loose = action as { [K in keyof BotAction]?: unknown } & Record<string, unknown>;
  switch (action.type) {
    case "Talk":
    case "AskQuestion":
      return loose.message == null ? "a message" : undefined;
    case "AskAudio":
      return isEmpty((loose.output as { audio?: unknown } | undefined)?.audio) ? "audio" : undefined;
    case "PlayAudio":
      return isEmpty(loose.audio) ? "audio" : undefined;
    case "SendDTMF":
      return loose.keys == null || loose.keys === "" ? "keys" : undefined;
    case "NLPAnalysis":
      return loose.text == null ? "text" : undefined;
    case "LLMChat":
      return loose.prompt == null ? "a prompt" : undefined;
    case "LLMOnePass":
      return loose.prompt == null ? "a prompt" : loose.input == null ? "input" : undefined;
    case "LLMToolResults":
      return loose.chatName == null || loose.chatName === "" ? "a chat name" : undefined;
    default:
      return undefined;
  }
}

function isEmpty(audio: unknown): boolean {
  return !(audio instanceof Uint8Array) || audio.length === 0;
}

/** Turns an action into the JSON BotRunner expects. */
export function actionToWire(action: BotAction): Wire {
  switch (action.type) {
    case "Talk":
      return {
        type: "Talk",
        message: action.message,
        spokenMessage: action.spokenMessage,
        usesSSML: action.usesSSML ?? false,
        languageCode: action.languageCode,
        channelType: action.channelType ?? "Unknown",
        voice: action.voice,
        canRecord: action.record ?? true,
        connectionId: connection(action.connectionId),
        name: action.name,
      };
    case "AskQuestion":
      return {
        type: "AskQuestion",
        message: action.message,
        spokenMessage: action.spokenMessage,
        usesSSML: action.usesSSML ?? false,
        voice: action.voice,
        sensitive: action.sensitive ?? false,
        ...question(action),
      };
    case "AskAudio":
      return {
        type: "Ask",
        output: {
          type: "AudioOutput",
          base64: base64(action.output.audio),
          format: WellKnown.audioFormat,
          repeatCount: action.output.repeatCount ?? 0,
        },
        ...question(action),
      };
    case "PlayAudio":
      return {
        type: "PlayAudio",
        audioAsBase64: base64(action.audio),
        format: WellKnown.audioFormat,
        repeatCount: action.repeatCount ?? 0,
        channelType: action.channelType ?? "Phone",
        connectionId: connection(action.connectionId),
        name: action.name,
      };
    case "SendDTMF":
      return { type: "SendDTMF", keys: action.keys, connectionId: connection(action.connectionId), name: action.name };
    case "SendSMS":
      return { type: "SendSMS", toNumber: action.toNumber, message: action.message, name: action.name };
    case "ClearAudio":
    case "EndConversation":
    case "CloseConnection":
      return { type: action.type, connectionId: connection(action.connectionId), name: action.name };
    case "CloseChannel":
      return {
        type: "CloseChannel",
        channel: action.channel ?? "Unknown",
        connectionId: connection(action.connectionId),
        name: action.name,
      };
    case "RecordMessage":
      return {
        type: "RecordMessage",
        skillId: action.skillId,
        maxSeconds: action.maxSeconds ?? 120,
        languageCode: action.languageCode,
        connectionId: connection(action.connectionId),
        name: action.name,
      };
    case "NLPAnalysis":
      return {
        type: "NLPAnalysis",
        text: action.text,
        instructions: action.instructions,
        intents: (action.intents ?? []).map(intent),
        entities: (action.entities ?? []).map(entity),
        sensitive: action.sensitive ?? false,
        connectionId: connection(action.connectionId),
        name: action.name,
      };
    case "LLMChat":
      return {
        type: "LLMHandling",
        chatName: action.chatName ?? "",
        channelType: action.channelType ?? "Unknown",
        systemPrompt: prompt(action.prompt),
        initialMessage: action.initialMessage,
        maxRounds: action.maxRounds ?? 5,
        sensitive: action.sensitive ?? false,
        allowOmnichannel: action.allowOmnichannel ?? false,
        regexReplacements: (action.replacements ?? []).map(replacement),
        spokenRegexReplacements: (action.spokenReplacements ?? []).map(replacement),
        voice: action.voice ?? "",
        connectionId: connection(action.connectionId),
        name: action.name,
      };
    case "LLMOnePass":
      return {
        type: "LLMOnePass",
        chatName: action.chatName ?? "",
        systemPrompt: prompt(action.prompt),
        input: action.input,
        maxRounds: action.maxRounds ?? 3,
        sensitive: action.sensitive ?? false,
        connectionId: connection(action.connectionId),
        name: action.name,
      };
    case "LLMToolResults":
      return {
        type: "LLMToolResults",
        chatName: action.chatName,
        results: (action.results ?? []).map((result) => ({
          name: result.name,
          values: { ...result.values },
          error: result.error,
        })),
        connectionId: connection(action.connectionId),
        name: action.name,
      };
    case "BackgroundListener":
      return {
        type: "BackgroundListener",
        languageCode: action.languageCode,
        triggers: (action.triggers ?? []).map(trigger),
        stopListeningOnTrigger: action.stopOnTrigger ?? false,
        interruptCurrentStep: action.interruptCurrentStep ?? true,
        connectionId: connection(action.connectionId),
        name: action.name,
      };
    case "StopListener":
      return {
        type: "StopListener",
        listenerName: action.listenerName ?? "",
        connectionId: connection(action.connectionId),
        name: action.name,
      };
    case "DialConnection":
      return {
        type: "DialConnection",
        to: action.to,
        asOtherConnection: action.presentCallerNumber ?? false,
        timeout: action.timeoutSeconds ?? 30,
        useAMD: action.detectAnsweringMachine ?? true,
        name: action.name,
      };
    case "DialSkill":
      return {
        type: "DialSkill",
        skillIdentifier: connection(action.skillId),
        skillName: action.skillName,
        timeout: action.timeoutSeconds ?? 30,
        asOtherConnection: action.presentCallerNumber ?? true,
        useQueue: action.useQueue ?? false,
        name: action.name,
      };
    case "ConnectCall":
      return {
        type: "ConnectCall",
        skillName: action.skillName,
        skillIdentifier: connection(action.skillId),
        to: action.to,
        timeout: action.timeoutSeconds ?? 30,
        politeHangup: action.politeHangup,
        name: action.name,
      };
    case "OutboundDial":
      return {
        type: "OutboundDial",
        to: action.to,
        from: action.from,
        timeout: action.timeoutSeconds ?? 30,
        useAMD: action.detectAnsweringMachine ?? true,
        connectionId: connection(action.connectionId),
        name: action.name,
      };
    case "Connect":
      return {
        type: "Connect",
        conversationStrategy: strategy(action.strategy ?? { type: "TransferStrategy" }),
        strategy: action.onHangup ?? "EndOnHangup",
        name: action.name,
      };
    case "TransferToBot":
      return {
        type: "TransferToBot",
        applicationId: action.applicationId,
        reason: action.reason,
        timeout: action.timeoutSeconds ?? 20,
        name: action.name,
      };
    case "EnterQueue":
      return {
        type: "EnterQueue",
        queueId: action.queueId,
        updateEverySeconds: action.updateEverySeconds ?? 60,
        giveUpWhenNobodyOnShiftSeconds: action.giveUpWhenNobodyOnShiftSeconds ?? 60,
        closeStrategy: action.closeStrategy ?? "EndOnHangup",
        offerCallback: action.offerCallback ?? false,
        callbackPrompts: action.callbackPrompts && { ...action.callbackPrompts },
        name: action.name,
      };
    case "LeaveQueue":
      return { type: "LeaveQueue", name: action.name };
    case "RequestCallback":
      return { type: "RequestCallback", number: action.number, name: action.name };
    default:
      return unknownType("action", action);
  }
}

function question(action: QuestionBase): Wire {
  return {
    languageCode: action.languageCode,
    channelType: action.channelType ?? "Unknown",
    voiceChannelOverrides: action.voiceTimeouts && {
      silenceTimeoutInMilliseconds: whole(action.voiceTimeouts.silenceMilliseconds),
      segmentationSilenceTimeoutInMilliseconds: whole(action.voiceTimeouts.pauseMilliseconds),
    },
    smsChannelOverrides: textTimeouts(action.SMSTimeouts),
    chatChannelOverrides: textTimeouts(action.chatTimeouts),
    canRecord: action.recordQuestion ?? true,
    canRecordResponse: action.recordAnswer ?? true,
    processOnHangup: action.processOnHangup ?? false,
    allowInterruption: action.allowInterruption ?? true,
    allowOmnichannel: action.allowOmnichannel ?? false,
    allowedInputs: (action.allowedInputs ?? []).map(input),
    connectionId: connection(action.connectionId),
    name: action.name,
  };
}

function textTimeouts(timeouts: TextTimeouts | undefined): Wire | undefined {
  return (
    timeouts && {
      silenceTimeoutInSeconds: whole(timeouts.silenceSeconds),
      segmentationSilenceInSeconds: whole(timeouts.pauseSeconds),
    }
  );
}

function input(allowed: AllowedInput): Wire {
  switch (allowed.type) {
    case "NumericInput":
      return {
        type: "NumericInput",
        minLength: allowed.minLength,
        maxLength: allowed.maxLength,
        allowDecimal: allowed.allowDecimal ?? false,
        regexValidation: allowed.pattern,
        finishDTMFKey: allowed.finishKey,
        voiceAndDTMFUsage: allowed.mode ?? "BothAllowed",
      };
    case "StringInput":
      return {
        type: "StringInput",
        minLength: allowed.minLength,
        maxLength: allowed.maxLength,
        regexValidation: allowed.pattern,
        finishDTMFKey: allowed.finishKey,
        voiceAndDTMFUsage: allowed.mode ?? "BothAllowed",
      };
    case "YesNoInput":
      return { type: "YesNoInput", voiceAndDTMFUsage: allowed.mode ?? "BothAllowed" };
    case "DTMFInput":
      return {
        type: "DTMFInput",
        allowedEntries: (allowed.options ?? []).map((option) => ({ key: option.key, keywords: [...(option.keywords ?? [])] })),
        voiceAndDTMFUsage: allowed.mode ?? "BothAllowed",
      };
    case "OtherInputs":
      return {
        type: "OtherInputs",
        allowIDontKnow: allowed.allowDontKnow ?? false,
        allowHelp: allowed.allowHelp ?? false,
        allowWait: allowed.allowWait ?? false,
        maxWaitInMinutes: allowed.maxWaitInMinutes ?? 0,
        onWaitMessage: allowed.onWaitMessage,
        onWaitEndedMessage: allowed.onWaitEndedMessage,
      };
    case "NLPInput":
      return {
        type: "NLPInput",
        instructions: allowed.instructions,
        intents: (allowed.intents ?? []).map(intent),
        entities: (allowed.entities ?? []).map(entity),
      };
    case "WebchatYesNoInput":
      return { type: "WebchatYesNoInput", yesLabel: allowed.yesLabel ?? "Yes", noLabel: allowed.noLabel ?? "No" };
    case "WebchatSelectionInput":
      return {
        type: "WebchatSelectionInput",
        options: (allowed.options ?? []).map((choice) => ({ value: choice.value, label: choice.label ?? choice.value })),
      };
    case "WebchatDateInput":
      return { type: "WebchatDateInput", minimum: date(allowed.minimum), maximum: date(allowed.maximum) };
    case "WebchatTimeInput":
      return {
        type: "WebchatTimeInput",
        minimum: time(allowed.minimum),
        maximum: time(allowed.maximum),
        stepSeconds: allowed.stepSeconds ?? 60,
      };
    case "WebchatEmailInput":
    case "WebchatPhoneNumberInput":
      return { type: allowed.type };
    case "WebchatCallInInput":
      return { type: "WebchatCallInInput", numberToCall: allowed.numberToCall, instructions: allowed.instructions };
    default:
      return unknownType("input", allowed);
  }
}

function prompt(value: Prompt): Wire {
  return {
    type: value.path == null ? "SystemPrompt" : "SystemPromptFile",
    path: value.path,
    topic: value.topic,
    role: value.role,
    documentation: documentation(value.documentation),
    allowedTools: (value.tools ?? []).map(tool),
    expectedOutcomes: (value.outcomes ?? []).map(outcome),
    providedProperties: (value.properties ?? []).map(field),
    maxSeconds: value.maxSeconds ?? 35,
    maxTotalRounds: value.maxTotalRounds ?? 12,
    maxInteractiveRounds: value.maxInteractiveRounds ?? 5,
  };
}

function documentation(value: Prompt["documentation"]): Wire | undefined {
  if (value == null) {
    return undefined;
  }

  return typeof value === "string"
    ? { type: "Documentation", rawText: value }
    : { type: "DocumentationFile", path: value.path };
}

function tool(value: Tool): Wire {
  switch (value.type) {
    case "RequestInput":
      return {
        type: "RequestInput",
        name: value.name ?? "RequestInput",
        description: value.description ?? "Ask the user a question and wait for their reply.",
      };
    case "DocumentSearch":
      return {
        type: "RAG",
        collectionName: value.collectionName,
        searchTags: value.searchTags && [...value.searchTags],
        name: value.name,
        description: value.description,
      };
    case "FunctionCall":
      return {
        type: "FunctionCall",
        parameters: (value.parameters ?? []).map(typedField),
        responseDescription: value.responseDescription,
        responseValues: (value.responseValues ?? []).map(typedField),
        name: value.name,
        description: value.description,
      };
    default:
      return unknownType("tool", value);
  }
}

function outcome(value: ExpectedOutcome): Wire {
  return {
    code: value.code,
    name: value.name,
    description: value.description,
    data: value.data == null ? undefined : outcomeData(value.data),
  };
}

function outcomeData(data: OutcomeData): Wire {
  switch (data.type) {
    case "TextOutcomeData":
      return { type: "StringOutcomeData", howToPopulate: data.howToPopulate };
    case "ValuesOutcomeData":
      return { type: "KVPsOutcomeData", kvPs: (data.values ?? []).map(field) };
    case "JSONOutcomeData":
      return { type: "JSONOutcomeData", schema: data.schema, properties: (data.properties ?? []).map(typedField) };
    default:
      return unknownType("outcome data", data);
  }
}

function trigger(value: Trigger): Wire {
  switch (value.type) {
    case "KeywordTrigger":
      return { type: "KeywordTrigger", keywords: [...(value.keywords ?? [])], name: value.name };
    case "KeyTrigger":
      return { type: "DTMFTrigger", key: value.key, name: value.name };
    default:
      return unknownType("trigger", value);
  }
}

function strategy(value: ConversationStrategy): Wire {
  switch (value.type) {
    case "TransferStrategy":
      return { type: "TransferConversationStrategy" };
    case "TranslationStrategy":
      return {
        type: "TranslationConversationStrategy",
        userLanguage: value.userLanguage,
        agentLanguage: value.agentLanguage,
        userVoice: value.userVoice,
        agentVoice: value.agentVoice,
        originalVoiceLevel: value.originalVoiceLevel ?? 0.2,
        reportUtterances: value.reportUtterances ?? false,
        maxWordsPerBatch: value.maxWordsPerBatch ?? 14,
        sensitive: value.sensitive ?? false,
      };
    default:
      return unknownType("strategy", value);
  }
}

function intent(value: NLPIntent): Wire {
  return { name: value.name, description: value.description };
}

function entity(value: NLPEntity): Wire {
  return {
    name: value.name,
    description: value.description,
    dataType: value.dataType ?? "string",
    allowedValues: value.allowedValues && [...value.allowedValues],
    properties: value.properties?.map(entity),
    required: value.required ?? false,
  };
}

function field(value: Field): Wire {
  return { name: value.name, description: value.description };
}

function typedField(value: TypedField): Wire {
  return { dataType: value.dataType ?? "string", name: value.name, description: value.description };
}

function replacement(value: Replacement): Wire {
  return { regex: value.regex, replacement: value.value };
}

function connection(id: string | undefined): string {
  return id ?? WellKnown.emptyId;
}

function base64(bytes: Uint8Array): string {
  return Buffer.from(bytes.buffer, bytes.byteOffset, bytes.byteLength).toString("base64");
}

function whole(value: number | undefined): number | undefined {
  return value == null ? undefined : Math.trunc(value);
}

function date(value: string | undefined): string | undefined {
  if (value != null && !/^\d{4}-\d{2}-\d{2}$/.test(value)) {
    throw new BotRunnerError(`'${value}' is not a date in the form 2026-01-31.`);
  }

  return value;
}

function time(value: string | undefined): string | undefined {
  if (value == null) {
    return undefined;
  }

  if (!/^\d{2}:\d{2}(:\d{2})?$/.test(value)) {
    throw new BotRunnerError(`'${value}' is not a time in the form 09:00:00.`);
  }

  return value.length === 5 ? `${value}:00` : value;
}

function unknownType(what: string, value: never): never {
  throw new BotRunnerError(`'${String((value as { type?: unknown }).type)}' is not a known ${what} type.`);
}
