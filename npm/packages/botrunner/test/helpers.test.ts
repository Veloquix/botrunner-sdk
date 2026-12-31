import { afterEach, expect, test, vi } from "vitest";
import { BotRunnerError, Conversation, DateParsing, Languages } from "../src/index.js";
import type { AllowedInput, BotAction, ChannelType, InputMode } from "../src/index.js";
import { channelTypes, readEnum } from "../src/internal/enums.js";
import { openSecret } from "../src/internal/secretCipher.js";
import { actionToWire } from "../src/internal/wire.js";
import { read, readJson } from "./fixtures.js";

afterEach(() => {
  vi.unstubAllGlobals();
});

interface SecretsFixture {
  key: string;
  secrets: { name: string; sealed: string; value: string }[];
  wrongName: { name: string; sealed: string };
}

test("secrets open with the conversation key", () => {
  const fixture = readJson<SecretsFixture>("secrets.json");

  for (const secret of fixture.secrets) {
    expect(openSecret(fixture.key, secret.name, secret.sealed)).toBe(secret.value);
  }

  expect(() => openSecret(fixture.key, fixture.wrongName.name, fixture.wrongName.sealed)).toThrow(BotRunnerError);
  expect(() => openSecret(fixture.key, "crm-key", "not base64!")).toThrow(BotRunnerError);
  expect(() => openSecret(undefined, "crm-key", fixture.secrets[0]?.sealed)).toThrow(BotRunnerError);
});

test("dates match the shared vectors", () => {
  const vectors = readJson<
    { text: string; earliest?: string; latest: string; result: string; date?: string; alternate?: string }[]
  >("dates.json");

  for (const vector of vectors) {
    const output = DateParsing.fromDigits(vector.text, { earliest: vector.earliest, latest: vector.latest });

    expect(output.result, `'${vector.text}' result`).toBe(vector.result);
    expect(output.date, `'${vector.text}' date`).toBe(vector.date);
    expect(output.alternate, `'${vector.text}' alternate`).toBe(vector.alternate);
  }
});

test("dates default to the last 120 years up to today", () => {
  const year = new Date().getFullYear();

  expect(DateParsing.fromDigits(`0101${year - 119}`).result).toBe("Resolved");
  expect(DateParsing.fromDigits(`0101${year - 121}`).result).toBe("Unparseable");
  expect(DateParsing.fromDigits(`0101${year + 1}`).result).toBe("Unparseable");
  expect(() => DateParsing.fromDigits("32284", { latest: "June 15" })).toThrow(BotRunnerError);
});

test("languages match the shared catalog", () => {
  const catalog = readJson<{ variants: { code: string }[] }[]>("../languages.json");
  const expected = catalog.flatMap((language) => language.variants.map((variant) => variant.code)).sort();
  const actual = Object.values(Languages)
    .flatMap((group) => Object.values<string>(group))
    .sort();

  expect(actual).toEqual(expected);
});

test("enums use BotRunner names", () => {
  const sms: ChannelType = "SMS";
  const keypad: InputMode = "DTMFAllowed";
  const conversation = Conversation.fromJson(read("requests/chat-answer.json"));
  conversation.say("text", "Hi", { channel: sms });
  conversation.ask("pin", "PIN?").acceptNumber({ mode: keypad });
  const [talk, ask] = conversation.toResponse().actions;

  expect(talk?.channelType).toBe("SMS");
  expect((ask?.allowedInputs as { voiceAndDTMFUsage: string }[])[0]?.voiceAndDTMFUsage).toBe("DTMFAllowed");
  expect(readEnum(channelTypes, "sms")).toBe("SMS");
  expect(readEnum(channelTypes, 2)).toBe("SMS");
  expect(readEnum(channelTypes, "Fax")).toBe("Unknown");
  expect(readEnum(channelTypes, null)).toBe("Unknown");
});

test("every action and part is written under its BotRunner name", () => {
  const audio = new Uint8Array([1]);
  const prompt = { topic: "Help." };
  const actions: Record<BotAction["type"], BotAction> = {
    Talk: { type: "Talk", name: "a", message: "m" },
    AskQuestion: { type: "AskQuestion", name: "a", message: "m" },
    AskAudio: { type: "AskAudio", name: "a", output: { audio } },
    PlayAudio: { type: "PlayAudio", name: "a", audio },
    SendDTMF: { type: "SendDTMF", name: "a", keys: "1" },
    SendSMS: { type: "SendSMS", name: "a", message: "m" },
    ClearAudio: { type: "ClearAudio", name: "a" },
    CloseChannel: { type: "CloseChannel", name: "a", channel: "Chat" },
    EndConversation: { type: "EndConversation", name: "a" },
    RecordMessage: { type: "RecordMessage", name: "a" },
    NLPAnalysis: { type: "NLPAnalysis", name: "a", text: "t" },
    LLMChat: { type: "LLMChat", name: "a", prompt },
    LLMOnePass: { type: "LLMOnePass", name: "a", prompt, input: "i" },
    LLMToolResults: { type: "LLMToolResults", name: "a", chatName: "c", results: [] },
    BackgroundListener: { type: "BackgroundListener", name: "a", triggers: [] },
    StopListener: { type: "StopListener", name: "a" },
    DialConnection: { type: "DialConnection", name: "a", to: "+15550000000" },
    DialSkill: { type: "DialSkill", name: "a", skillName: "s" },
    ConnectCall: { type: "ConnectCall", name: "a", skillName: "s" },
    OutboundDial: { type: "OutboundDial", name: "a", to: "+15550000000", from: "+15550000001" },
    Connect: { type: "Connect", name: "a" },
    CloseConnection: { type: "CloseConnection", name: "a" },
    TransferToBot: { type: "TransferToBot", name: "a", applicationId: "00000000-0000-0000-0000-000000000061" },
    EnterQueue: { type: "EnterQueue", name: "a", queueId: "00000000-0000-0000-0000-000000000080" },
    LeaveQueue: { type: "LeaveQueue", name: "a" },
    RequestCallback: { type: "RequestCallback", name: "a" },
  };

  const wireTypes = Object.fromEntries(Object.values(actions).map((action) => [action.type, actionToWire(action).type]));
  expect(wireTypes).toStrictEqual({
    Talk: "Talk",
    AskQuestion: "AskQuestion",
    AskAudio: "Ask",
    PlayAudio: "PlayAudio",
    SendDTMF: "SendDTMF",
    SendSMS: "SendSMS",
    ClearAudio: "ClearAudio",
    CloseChannel: "CloseChannel",
    EndConversation: "EndConversation",
    RecordMessage: "RecordMessage",
    NLPAnalysis: "NLPAnalysis",
    LLMChat: "LLMHandling",
    LLMOnePass: "LLMOnePass",
    LLMToolResults: "LLMToolResults",
    BackgroundListener: "BackgroundListener",
    StopListener: "StopListener",
    DialConnection: "DialConnection",
    DialSkill: "DialSkill",
    ConnectCall: "ConnectCall",
    OutboundDial: "OutboundDial",
    Connect: "Connect",
    CloseConnection: "CloseConnection",
    TransferToBot: "TransferToBot",
    EnterQueue: "EnterQueue",
    LeaveQueue: "LeaveQueue",
    RequestCallback: "RequestCallback",
  });

  const inputs: Record<AllowedInput["type"], AllowedInput> = {
    NumericInput: { type: "NumericInput" },
    StringInput: { type: "StringInput" },
    YesNoInput: { type: "YesNoInput" },
    DTMFInput: { type: "DTMFInput", options: [] },
    OtherInputs: { type: "OtherInputs" },
    NLPInput: { type: "NLPInput" },
    WebchatYesNoInput: { type: "WebchatYesNoInput" },
    WebchatSelectionInput: { type: "WebchatSelectionInput", options: [{ value: "a" }] },
    WebchatDateInput: { type: "WebchatDateInput" },
    WebchatTimeInput: { type: "WebchatTimeInput" },
    WebchatEmailInput: { type: "WebchatEmailInput" },
    WebchatPhoneNumberInput: { type: "WebchatPhoneNumberInput" },
    WebchatCallInInput: { type: "WebchatCallInInput" },
  };
  const question = actionToWire({ type: "AskQuestion", name: "a", message: "m", allowedInputs: Object.values(inputs) });

  expect((question.allowedInputs as { type: string }[]).map((input) => input.type)).toEqual([
    "NumericInput",
    "StringInput",
    "YesNoInput",
    "DTMFInput",
    "OtherInputs",
    "NLPInput",
    "WebchatYesNoInput",
    "WebchatSelectionInput",
    "WebchatDateInput",
    "WebchatTimeInput",
    "WebchatEmailInput",
    "WebchatPhoneNumberInput",
    "WebchatCallInInput",
  ]);
  expect((question.allowedInputs as { options?: unknown }[])[7]?.options).toEqual([{ value: "a", label: "a" }]);
});

test("secrets are fetched from BotRunner and opened", async () => {
  const fixture = readJson<SecretsFixture>("secrets.json");
  const sealed = fixture.secrets[0];
  const requests: { url: string; init: RequestInit }[] = [];
  vi.stubGlobal("fetch", async (url: URL, init: RequestInit) => {
    requests.push({ url: String(url), init });
    return Response.json({ secrets: { "crm-key": sealed?.sealed } });
  });

  const conversation = Conversation.fromJson(read("requests/chat-answer.json"));
  expect(await conversation.getSecret("app-token", "crm-key")).toBe("s3cr3t-value");

  const [request] = requests;
  expect(request?.url).toBe(
    "https://botrunner.example.test/v1/conversations/00000000-0000-0000-0000-000000000001/secrets",
  );
  expect(request?.init.method).toBe("POST");
  expect(request?.init.headers).toMatchObject({ authorization: "Bearer app-token", "content-type": "application/json" });
  expect(request?.init.body).toBe('{"names":["crm-key"]}');
});

test("files are fetched from BotRunner with each path segment escaped", async () => {
  const requests: { url: string; init: RequestInit }[] = [];
  vi.stubGlobal("fetch", async (url: URL, init: RequestInit) => {
    requests.push({ url: String(url), init });
    return new Response("# Returns", { headers: { "content-type": "text/markdown" } });
  });

  const conversation = Conversation.fromJson(read("requests/chat-answer.json"));
  const file = await conversation.getFile("app-token", "/docs/returns & refunds.md");

  expect(file.asText()).toBe("# Returns");
  expect(file.contentType).toBe("text/markdown");
  expect(file.path).toBe("/docs/returns & refunds.md");
  expect(requests[0]?.url).toBe(
    "https://botrunner.example.test/v1/conversations/00000000-0000-0000-0000-000000000001/files/docs/returns%20%26%20refunds.md",
  );
  expect(requests[0]?.init.method).toBe("GET");
  expect(requests[0]?.init.headers).toMatchObject({ authorization: "Bearer app-token" });
});

test("a refusal from BotRunner is an SDK error", async () => {
  vi.stubGlobal("fetch", async () => new Response("no such secret", { status: 404, statusText: "Not Found" }));
  const conversation = Conversation.fromJson(read("requests/chat-answer.json"));

  await expect(conversation.getSecrets("app-token", ["nope"])).rejects.toThrow(
    "BotRunner refused secrets: 404 Not Found. no such secret",
  );
  await expect(
    Conversation.fromJson({ conversationId: "00000000-0000-0000-0000-000000000001" }).getFile("app-token", "a.txt"),
  ).rejects.toThrow(BotRunnerError);
});
