import { expect, test } from "vitest";
import { BotRouter, BotRunnerError, Conversation, Languages, MessageCatalog, Placeholder } from "../src/index.js";
import type { BotAction } from "../src/index.js";
import { read } from "./fixtures.js";

const chat = () => Conversation.fromJson(read("requests/chat-answer.json"));
const call = () => Conversation.fromJson(read("requests/call-received.json"));

interface Order {
  id: number;
  items: string[];
}

test("nothing changed sends no updates", () => {
  const response = chat().toResponse();

  expect(response.actions).toEqual([]);
  expect(response.dataUpdates).toEqual([]);
});

test("variables read and convert", () => {
  const variables = chat().variables;

  expect(variables.get("customer.tier")).toBe("gold");
  expect(variables.get("missing")).toBeUndefined();
  expect(variables.get("missing", "fallback")).toBe("fallback");
  expect(variables.getNumber("FailureCount")).toBe(2);
  expect(variables.getBoolean("user.verified")).toBe(true);
  expect(variables.getNumber("missing")).toBeUndefined();
  expect(variables.getNumber("missing", 0)).toBe(0);
  expect(variables.getNumber("customer.tier")).toBeUndefined();
  expect(variables.getBoolean("customer.tier", false)).toBe(false);
  expect(variables.getJson("customer.tier")).toBeUndefined();
  expect(variables.has("pin")).toBe(true);
  expect(variables.names).toContain("order");
  expect(variables.size).toBe(15);
  expect(new Map(variables).get("pin")).toBe("1234");

  const order = variables.getJson<Order>("order");
  expect(order?.id).toBe(42);
  expect(order?.items).toEqual(["tea", "cups"]);
});

test("variables write and round-trip", () => {
  const variables = chat().variables;

  variables.set("order", { id: 7, items: ["mug"] } satisfies Order);
  variables.set("ratio", 1.5);
  variables.set("flag", true);
  variables.set("pin", "9999");
  variables.set("customer.tier", null);

  expect(variables.getJson<Order>("order")?.id).toBe(7);
  expect(variables.get("ratio")).toBe("1.5");
  expect(variables.get("flag")).toBe("true");
  expect(variables.isSensitive("pin")).toBe(true);
  expect(variables.has("customer.tier")).toBe(false);
});

test("variable flags are kept by a plain set and replaced by options", () => {
  const conversation = chat();
  conversation.variables.set("pin", "9999");
  conversation.variables.set("customer.tier", "silver", { sensitive: true });

  const [update] = conversation.toResponse().dataUpdates;
  expect(update).toStrictEqual({
    type: "SetVariables",
    variables: {
      pin: { value: "9999", isSensitive: true, availableToAgent: false },
      "customer.tier": { value: "silver", isSensitive: true, availableToAgent: false },
    },
  });
});

test("setting the same value is not a change", () => {
  const conversation = chat();
  conversation.variables.set("customer.tier", "gold");
  conversation.tags.add("vip");

  expect(conversation.toResponse().dataUpdates).toEqual([]);
});

test("tags behave like a set", () => {
  const tags = chat().tags;

  expect([...tags]).toEqual(["billing", "vip"]);
  expect(tags.has("billing")).toBe(true);
  expect(tags.delete("billing")).toBe(true);
  expect(tags.delete("billing")).toBe(false);
  tags.add(" ");
  expect(tags.size).toBe(1);
});

test("language defaults and validates", () => {
  const conversation = call();

  expect(conversation.language).toBe("en-US");
  expect(conversation.variables.has("CurrentLanguage")).toBe(false);
  conversation.language = Languages.Spanish.Mexico;
  expect(conversation.variables.get("CurrentLanguage")).toBe("es-MX");
  expect(() => {
    conversation.language = " ";
  }).toThrow(BotRunnerError);
});

test("settings clear when unset", () => {
  const conversation = chat();
  conversation.parkingMinutes = 20;
  conversation.parkingMinutes = undefined;
  conversation.timeZone = "  ";

  expect(conversation.parkingMinutes).toBeUndefined();
  expect(conversation.timeZone).toBeUndefined();
  expect(conversation.variables.has("ParkingMinutes")).toBe(false);
});

test("expectContacts appends without duplicates", () => {
  const conversation = chat();
  conversation.expectContacts("+15551230001", " Dana@Example.test ", "dana@example.test", "");

  expect(conversation.variables.get("ExpectedContacts")).toBe("+15551230001,Dana@Example.test");
});

test("text reads the catalog in the conversation language", () => {
  const messages = new MessageCatalog().add("greeting", "en-US", "Hello").add("greeting", { "es-MX": "Hola" });
  const conversation = Conversation.fromJson(read("requests/chat-answer.json"), { messages });

  expect(conversation.text("greeting")).toBe("Hola");
  expect(() => conversation.text("farewell")).toThrow(BotRunnerError);
  expect(new MessageCatalog({ bye: { "en-US": "Goodbye" } }).find("bye", "en-US")).toBe("Goodbye");
});

test("asking on a channel that is not open throws", () => {
  expect(() => call().ask("q", "Hi?", { channel: "Chat" })).toThrow(BotRunnerError);
  expect(() => chat().ask("q", "Hi?", { channel: "Phone" })).toThrow(BotRunnerError);
  chat().ask("q", "Hi?", { channel: "SMS" });
});

test("incomplete actions are rejected", () => {
  const conversation = call();
  conversation.add({ type: "LlmChat", name: "chat" } as BotAction);

  expect(() => conversation.toResponseJson()).toThrow(BotRunnerError);
  expect(() => conversation.toResponseJson()).toThrow(/chat/);
});

test("queued actions are copies filled in from the conversation", () => {
  const conversation = chat();
  const talk: BotAction = { type: "Talk", name: "hi", message: "Hola" };
  conversation.add(talk);

  expect(talk).toStrictEqual({ type: "Talk", name: "hi", message: "Hola" });
  expect(conversation.actions).toStrictEqual([
    { type: "Talk", name: "hi", message: "Hola", languageCode: "es-MX", channelType: "Chat" },
  ]);
});

test("picker dates and times are checked", () => {
  const conversation = chat();
  conversation.ask("time", "What time?").showTimePicker({ minimum: "09:00", maximum: "17:30:00" });

  const [ask] = conversation.toResponse().actions;
  expect(ask?.allowedInputs).toStrictEqual([
    { type: "WebchatTimeInput", minimum: "09:00:00", maximum: "17:30:00", stepSeconds: 60 },
  ]);

  conversation.ask("when", "When?").showDatePicker({ minimum: "January 1st" });
  expect(() => conversation.toResponseJson()).toThrow(BotRunnerError);
});

test("placeholders use BotRunner syntax", () => {
  expect(Placeholder.variable("name")).toBe("$V{name}");
  expect(Placeholder.secret("crm-key")).toBe("$S{crm-key}");
});

test("an unreadable body is an SDK error", () => {
  expect(() => Conversation.fromJson("{ nope")).toThrow(BotRunnerError);
  expect(() => Conversation.fromJson("null")).toThrow(BotRunnerError);
  expect(() => Conversation.fromJson("[]")).toThrow(BotRunnerError);
});

test("the router picks event, then start, then action, then fallback", async () => {
  let hit: string | undefined;
  const mark = (name: string) => () => {
    hit = name;
  };

  const router = new BotRouter()
    .onEvent("ConversationEnded", (_conversation, event) => {
      hit = `ended:${event.byUser}`;
    })
    .onStart(mark("start"))
    .on("ask-name", mark("name"))
    .otherwise(mark("fallback"));

  await router.handle(call());
  expect(hit).toBe("start");

  await router.handle(chat());
  expect(hit).toBe("name");

  await router.handle(Conversation.fromJson(read("requests/ready.json")));
  expect(hit).toBe("fallback");

  const ended = {
    conversationId: "00000000-0000-0000-0000-000000000001",
    lastAction: "ask-name",
    state: { type: "ConversationEnded", byUser: true },
  };
  await router.handle(Conversation.fromJson(ended));
  expect(hit).toBe("ended:true");

  router.onEvent("Unknown", (_conversation, event) => {
    hit = `unknown:${event.name}`;
  });
  await router.handle(Conversation.fromJson({ lastAction: "ask-name", state: { type: "FromTheFuture" } }));
  expect(hit).toBe("unknown:FromTheFuture");
});
