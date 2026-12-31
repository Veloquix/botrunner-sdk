import { expect, test } from "vitest";
import { ConnectCall, Conversation, ExpectedOutcome, Placeholder } from "../src/index.js";
import { expectMatches, read } from "./fixtures.js";

// The same three scenarios are implemented in every language's SDK and must produce the same response
// JSON, which is what keeps the SDKs wire-compatible with each other.

const secondary = "00000000-0000-0000-0000-000000000003";
const caller = { accountId: "1001", applicationId: "app-1" };

test("call received: greets and asks", () => {
  const conversation = Conversation.fromJson(read("requests/call-received.json"), caller);
  const event = conversation.event;

  if (event.type !== "CallReceived") {
    throw new Error(`Unexpected event ${event.type}`);
  }
  expect(conversation.lastAction).toBeUndefined();
  expect(conversation.channel).toBe("Phone");
  expect(conversation.userNumber).toBe("+15551230001");
  expect(conversation.botNumber).toBe("+15559870000");
  expect(conversation.language).toBe("en-US");
  expect(conversation.saveCustomerHistory).toBe(true);
  expect(event.SIPHeaders["X-Campaign"]).toBe("spring");

  conversation.variables.set("greeted", "yes");
  conversation.tags.add("inbound");
  conversation.say("greeting", "Thanks for calling Dr. Seda.", { spokenMessage: "Thanks for calling Dr. say-duh." });
  conversation
    .ask("ask-reason", "How can we help?")
    .acceptMenu({ key: "1", keywords: ["appointment", "booking"] }, { key: "2", keywords: ["billing"] })
    .allowHelp()
    .allowWait("Take your time.", "Are you still there?", 2)
    .withVoiceTimeouts({ silenceMilliseconds: 6000, pauseMilliseconds: 800 });

  expectMatches("responses/call-received.json", conversation.toResponseJson());
});

test("chat answer: updates variables and tags", () => {
  const conversation = Conversation.fromJson(read("requests/chat-answer.json"), caller);
  const answer = conversation.event;

  if (answer.type !== "StringAnswerReceived") {
    throw new Error(`Unexpected event ${answer.type}`);
  }
  expect(answer.value).toBe("Dana");
  expect(answer.questionName).toBe("ask-name");
  expect(conversation.lastAction).toBe("ask-name");
  expect(conversation.channel).toBe("Chat");
  expect(conversation.language).toBe("es-MX");
  expect(conversation.failures).toBe(2);
  expect(conversation.variables.isSensitive("pin")).toBe(true);
  expect(conversation.variables.isSharedWithAgent("customer.tier")).toBe(true);
  expect(conversation.sender.isVerified).toBe(true);
  expect(conversation.sender.name).toBe("Dana Reyes");
  expect(conversation.sender.attribute("accountId")).toBe("A-17");
  expect(conversation.sender.channel).toBe("webchat");
  expect(conversation.sender.address).toBe("chat-123");
  expect(conversation.sender.pageUrl).toBe("https://shop.example.test/help");
  expect(conversation.transcript).toHaveLength(2);
  expect(conversation.transcript[1]?.speaker).toBe("User");
  expect(conversation.customerHistory?.customer?.name).toBe("Dana Reyes");
  expect(conversation.customerHistory?.conversations[0]?.summary).toBe("Asked about a late order.");
  expect(conversation.secretNames).toEqual(["crm-key"]);
  expect(conversation.files).toEqual(["prompts/support.json", "docs/returns.md"]);
  expect(conversation.tags.size).toBe(2);

  conversation.variables.set("name", answer.value);
  conversation.variables.set("customer.tier", "platinum");
  conversation.variables.set("card", "4111111111111111", { sensitive: true });
  conversation.variables.set("visits", 3);
  conversation.variables.delete("scratch");
  conversation.failures = 0;
  conversation.timeZone = "America/Chicago";
  conversation.parkConversation = true;
  conversation.parkingMinutes = 30;
  conversation.customerHistoryDetails = "asked about order 42";
  conversation.expectContacts("+15551230001", "dana@example.test", "code:123456");
  conversation.tags.add("returning");
  conversation.tags.add("vip");
  conversation.tags.delete("billing");

  conversation.say("thanks", `Gracias, ${Placeholder.variable("name")}.`);
  conversation
    .ask("ask-topic", "¿En qué podemos ayudarte?")
    .showChoices({ value: "order", label: "Mi pedido" }, { value: "other", label: "Otra cosa" })
    .acceptNaturalLanguage({
      instructions: "Summarize what the customer wants in one sentence.",
      intents: [
        { name: "order", description: "Asking about an order" },
        { name: "other", description: "Anything else" },
      ],
      entities: [{ name: "orderId", description: "The order number", dataType: "integer", required: true }],
    })
    .withChatTimeouts({ silenceSeconds: 0 });

  expectMatches("responses/chat-answer.json", conversation.toResponseJson());
});

test("ready: every action", () => {
  const conversation = Conversation.fromJson(read("requests/ready.json"), caller);

  expect(conversation.event.type).toBe("Ready");
  expect(conversation.secondary?.id).toBe(secondary);
  expect(conversation.secondary?.channels.phone?.isOutbound).toBe(true);

  const audio = new Uint8Array([0, 1, 2, 3, 250, 251, 252, 253]);

  conversation.say("say", "Hello.", {
    channel: "SMS",
    language: "fr-FR",
    voice: "voice-1",
    usesSSML: true,
    connectionId: secondary,
  });
  conversation.playAudio("play", audio, { repeatCount: 2 });
  conversation.sendDTMF("keys", "1#");
  conversation.sendSMS("text", "Your code is 1234.", { toNumber: "+15550001111" });
  conversation.analyze("analyze", "I want to cancel", {
    instructions: "Why are they calling?",
    intents: [{ name: "cancel", description: "Wants to cancel" }],
    entities: [{ name: "reason", allowedValues: ["price", "moving"] }],
    sensitive: true,
  });
  conversation.add({
    type: "LLMChat",
    name: "chat",
    chatName: "booking",
    initialMessage: "I need an appointment",
    maxRounds: 8,
    sensitive: true,
    allowOmnichannel: true,
    voice: "voice-2",
    replacements: [{ regex: "Dr\\. Seda", value: "Dr. Seda" }],
    spokenReplacements: [{ regex: "Seda", value: "say-duh" }],
    prompt: {
      topic: "Book an appointment for the caller.",
      role: "A friendly scheduler.",
      documentation: "We are open 9 to 5 on weekdays.",
      maxSeconds: 60,
      maxTotalRounds: 10,
      maxInteractiveRounds: 4,
      tools: [
        { type: "RequestInput" },
        {
          type: "DocumentSearch",
          name: "policies",
          description: "Search office policies.",
          collectionName: "policies",
          searchTags: ["office"],
        },
        {
          type: "FunctionCall",
          name: "findSlots",
          description: "Finds open appointment slots.",
          parameters: [{ name: "day", description: "The day to search", dataType: "string" }],
          responseDescription: "The open slots.",
          responseValues: [{ name: "slots", description: "Comma-separated times" }],
        },
      ],
      outcomes: [
        ExpectedOutcome.values(
          "BOOKED",
          "Booked",
          "An appointment was booked.",
          { name: "day", description: "The day" },
          { name: "time", description: "The time" },
        ),
        ExpectedOutcome.text("MESSAGE", "Message", "The caller left a message.", "The message, word for word."),
        ExpectedOutcome.JSON("TICKET", "Ticket", "A ticket is needed.", { name: "priority", description: "low or high" }),
        ExpectedOutcome.JSON("RAW", "Raw", "Raw JSON.", '{"type":"object"}'),
      ],
      properties: [{ name: "callerName", description: "Dana" }],
    },
  });
  conversation.add({
    type: "LLMOnePass",
    name: "one-pass",
    input: "Tuesday at 3",
    prompt: { path: "prompts/support.json", documentation: { path: "docs/returns.md" } },
  });
  conversation.answerToolCalls(
    "tool-results",
    "booking",
    { name: "findSlots", values: { slots: "15:00,16:00" } },
    { name: "lookup", error: "not found" },
  );
  conversation.listen("listen", ["agent", "representative"], { stopOnTrigger: true, interruptCurrentStep: false });
  conversation.add({ type: "BackgroundListener", name: "listen-key", triggers: [{ type: "KeyTrigger", name: "zero", key: "0" }] });
  conversation.stopListening("stop-listening", { listenerName: "listen" });
  conversation.dial("dial", "+15554440002", { timeoutSeconds: 20, presentCallerNumber: true, detectAnsweringMachine: false });
  conversation.dialSkill("dial-skill", "reception", { timeoutSeconds: 25, useQueue: true });
  conversation.connectCallToSkill("connect-call", "sales");
  conversation.connectCall("connect-call-agent", ConnectCall.agent("00000000-0000-0000-0000-000000000080"), {
    politeHangup: "Sorry, the caller hung up.",
    timeoutSeconds: 20,
  });
  conversation.connectCall("connect-call-location", ConnectCall.location("00000000-0000-0000-0000-000000000081"));
  conversation.add({ type: "OutboundDial", name: "call-out", to: "+15551230001", from: "+15559870000", timeoutSeconds: 15 });
  conversation.connect("connect", { onHangup: "KeepAliveForUser" });
  conversation.connectWithTranslation("connect-translated", "es-MX");
  conversation.add({ type: "CloseConnection", name: "close-agent", connectionId: secondary });
  conversation.add({ type: "CloseChannel", name: "close-sms", channel: "SMS" });
  conversation.add({ type: "ClearAudio", name: "clear" });
  conversation.add({
    type: "EnterQueue",
    name: "queue",
    queueId: "00000000-0000-0000-0000-000000000080",
    updateEverySeconds: 30,
    offerCallback: true,
    closeStrategy: "KeepAlive",
    callbackPrompts: { offer: "Want a callback in {minutes} minutes?" },
  });
  conversation.leaveQueue("leave-queue");
  conversation.requestCallback("callback", { number: "+15551230001" });
  conversation.transferToBot("transfer", "00000000-0000-0000-0000-000000000061", {
    reason: "billing question",
    timeoutSeconds: 10,
  });
  conversation.recordMessage("voicemail", { skillId: "00000000-0000-0000-0000-000000000099", maxSeconds: 90 });
  conversation
    .askWithAudio("ask-audio", audio, { repeatCount: 1 })
    .acceptNumber({ minLength: 4, maxLength: 6, allowDecimal: true, pattern: "^\\d+$", finishKey: "#", mode: "DTMFAllowed" })
    .acceptText({ minLength: 1, maxLength: 50, mode: "VoiceAllowed" })
    .acceptYesNo()
    .allowDontKnow()
    .showYesNoButtons({ yesLabel: "Sí", noLabel: "No" })
    .showDatePicker({ minimum: "2026-01-01", maximum: "2026-12-31" })
    .showTimePicker({ minimum: "09:00:00", maximum: "17:30:00", stepSeconds: 900 })
    .showEmailField()
    .showPhoneNumberField()
    .showCallIn({ numberToCall: "+15559870000", instructions: "Keep this chat open." })
    .withSMSTimeouts({ silenceSeconds: 120, pauseSeconds: 5 });
  conversation.end("goodbye");

  expectMatches("responses/ready.json", conversation.toResponseJson());
  expect(conversation.toResponse().actions).toHaveLength(conversation.actions.length);
});
