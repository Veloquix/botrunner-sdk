import { expect, test } from "vitest";
import { isAnswer, isEvent, isKnownEvent, type BotEvent, type EventOf, type EventType, type UnknownEvent } from "../src/index.js";
import { parseEvent } from "../src/internal/parse.js";
import { readJson } from "./fixtures.js";

const events = readJson<unknown[]>("events.json").map(parseEvent);

function all<T extends EventType>(type: T): EventOf<T>[] {
  return events.filter((event): event is EventOf<T> => isEvent(event, type));
}

function single<T extends EventType>(type: T): EventOf<T> {
  const [first] = all(type);
  if (!first) {
    throw new Error(`There is no ${type} event.`);
  }

  return first;
}

function unknownEvents(): UnknownEvent[] {
  return events.filter((event): event is UnknownEvent => !isKnownEvent(event));
}

test("every known event is recognized", () => {
  expect(events).toHaveLength(49);
  expect(unknownEvents()).toHaveLength(1);
  expect(events.every((event) => event.type !== ("" as string))).toBe(true);
  expect(events.filter(isKnownEvent)).toHaveLength(48);
  expect(events.filter(isAnswer)).toHaveLength(9);
});

test("an unknown event keeps what it can", () => {
  const [unknown] = unknownEvents();

  expect(unknown?.type).toBe("Unknown");
  expect(unknown?.name).toBe("SomethingFromTheFuture");
  expect(unknown?.channel).toBe("Chat");
  expect(unknown?.connectionId).toBe("00000000-0000-0000-0000-000000000002");
  expect((unknown?.raw as { shiny: boolean }).shiny).toBe(true);
});

test("answers carry their values", () => {
  const number = single("NumericAnswerReceived");
  expect(number.value).toBe(42.5);
  expect(number.usedKeypad).toBe(true);
  expect(number.validationFailures).toEqual(["AboveMaxLength"]);
  expect(number.questionName).toBe("q");
  expect(number.channel).toBe("Phone");
  expect(number.timestamp).toEqual(new Date(Date.UTC(2026, 5, 15, 14, 5, 0)));

  expect(single("StringAnswerReceived").value).toBe("hello");
  expect(single("YesNoAnswerReceived").value).toBe(true);
  expect(single("DTMFAnswerReceived").key).toBe("2");
  expect(single("InvalidAnswerReceived").reason).toBe("Silence");

  const nlp = single("NLPAnswerReceived");
  expect(nlp.reply).toBe("wants to cancel");
  expect(nlp.intent).toBe("cancel");
  expect(nlp.entities.orderId).toBe("42");
  expect(nlp.confidence?.answer).toBe("medium");
});

test("conversation events carry their details", () => {
  const call = single("CallReceived");
  expect(call.mayBeJunk).toBe(true);
  expect(call.SIPHeaders["X-A"]).toBe("1");
  expect(call.transferredFrom?.reason).toBe("billing question");

  expect(single("OutboundCallStarted").answerer).toBe("Human");
  expect(single("SMSReceived").text).toBe("hi");
  expect(single("ChannelClosed").channel).toBe("SMS");
  expect(single("Stalled").maxIdleSeconds).toBe(30);
  expect(single("ConnectionMissed").reason).toBe("Closed");
  expect(single("ConnectionMade").answerer).toBe("NotChecked");
  expect(single("ConnectCallFinished").outcome).toBe("Connected");
  expect(single("ConnectCallFinished").connectionId).toBe("00000000-0000-0000-0000-000000000003");
  expect(single("ListenerTriggered").keyword).toBe("supervisor");
  expect(single("UtteranceTranslated").translation).toBe("hello");
  expect(single("MessageRecorded").seconds).toBe(23);

  const ended = single("ConversationEnded");
  expect(ended.byUser).toBe(true);
  expect(ended.parkedUntil).toEqual(new Date(Date.UTC(2026, 5, 15, 14, 30, 0)));
  expect(ended.transferredTo).toBe("00000000-0000-0000-0000-000000000061");
});

test("queue events carry their details", () => {
  const entered = single("QueueEntered");
  expect(entered.position).toBe(3);
  expect(entered.estimatedWaitSeconds).toBe(240);
  expect(entered.callbackOffered).toBe(true);

  expect(single("QueueCallbackRefused").reason).toBe("InvalidNumber");
  expect(single("QueueLeft").reason).toBe("QueueFull");
  expect(single("QueueCallbackScheduled").offeredByBotRunner).toBe(true);
  expect(single("QueueCallbackAnswered").attempt).toBe(2);
  expect(single("QueueConnected").agentId).toBe("00000000-0000-0000-0000-000000000090");
});

test("LLM outcomes are flattened", () => {
  const completed = all("LLMComplete");
  const outcomes = completed.map((event) => event.outcome);

  expect(outcomes[0]?.code).toBe("BOOKED");
  expect(outcomes[0]?.values.day).toBe("Tuesday");
  expect(outcomes[0]?.values.time).toBe("15:00");
  expect(outcomes[0]?.isFailure).toBe(false);

  expect(outcomes[1]?.isFailure).toBe(true);
  expect(outcomes[1]?.text).toBe("timed out");

  expect(outcomes[2]?.JSON).toBe('{"priority":"high"}');
  expect(outcomes[3]?.code).toBe("DONE");
  expect(outcomes[3]?.values).toEqual({});

  expect(completed[0]?.transcript[0]?.speaker).toBe("LLM");
  expect(completed[0]?.transcript[0]?.chat).toBe("booking");

  const calls = single("LLMToolCalls");
  expect(calls.calls[0]?.name).toBe("findSlots");
  expect(calls.calls[0]?.parameters.day).toBe("Tuesday");

  expect(single("NLPAnalysisComplete").reply).toBe("billing");
});

test("unknown enum values do not break parsing", () => {
  const missed: BotEvent = parseEvent({ type: "ConnectionMissed", reason: "SolarFlare" });

  expect(missed.type === "ConnectionMissed" && missed.reason).toBe("Unknown");
});

test("a connect call outcome this SDK does not know is never read as connected", () => {
  const finished: BotEvent = parseEvent({ type: "ConnectCallFinished", outcome: "SolarFlare" });

  expect(finished.type === "ConnectCallFinished" && finished.outcome).toBe("Unknown");
  expect(finished.connectionId).toBe("00000000-0000-0000-0000-000000000000");
});

test("the type is found wherever it is and however it is cased", () => {
  const event = parseEvent({ Text: "hi", CHANNEL: "sms", TYPE: "smsreceived" });

  expect(event).toStrictEqual({
    type: "SMSReceived",
    connectionId: "00000000-0000-0000-0000-000000000000",
    channel: "SMS",
    text: "hi",
  });
});

test("a missing event is an unknown event with no name", () => {
  expect(parseEvent(undefined)).toStrictEqual({
    type: "Unknown",
    name: "",
    connectionId: "00000000-0000-0000-0000-000000000000",
    raw: undefined,
  });
});

test("switching on the type narrows without a guard", () => {
  const seen: string[] = [];
  for (const event of events) {
    switch (event.type) {
      case "Unknown":
        seen.push(`unknown:${event.name}`);
        break;
      case "CallReceived":
        seen.push(`call:${event.mayBeJunk}`);
        break;
      case "StringAnswerReceived":
        seen.push(`text:${event.value}`);
        break;
      default:
        break;
    }
  }

  expect(seen).toEqual(["text:hello", "call:true", "unknown:SomethingFromTheFuture"]);
});
