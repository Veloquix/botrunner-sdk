package com.veloquix.botrunner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.veloquix.botrunner.actions.BackgroundListener;
import com.veloquix.botrunner.actions.CallbackPrompts;
import com.veloquix.botrunner.actions.Choice;
import com.veloquix.botrunner.actions.ClearAudio;
import com.veloquix.botrunner.actions.CloseChannel;
import com.veloquix.botrunner.actions.CloseConnection;
import com.veloquix.botrunner.actions.ConnectCall;
import com.veloquix.botrunner.actions.DocumentSearch;
import com.veloquix.botrunner.actions.DocumentationFile;
import com.veloquix.botrunner.actions.ExpectedOutcome;
import com.veloquix.botrunner.actions.Field;
import com.veloquix.botrunner.actions.FunctionCall;
import com.veloquix.botrunner.actions.KeyTrigger;
import com.veloquix.botrunner.actions.LLMChat;
import com.veloquix.botrunner.actions.LLMOnePass;
import com.veloquix.botrunner.actions.MenuOption;
import com.veloquix.botrunner.actions.NLPEntity;
import com.veloquix.botrunner.actions.NLPIntent;
import com.veloquix.botrunner.actions.OutboundDial;
import com.veloquix.botrunner.actions.Prompt;
import com.veloquix.botrunner.actions.PromptFile;
import com.veloquix.botrunner.actions.Replacement;
import com.veloquix.botrunner.actions.RequestInput;
import com.veloquix.botrunner.actions.ToolResult;
import com.veloquix.botrunner.actions.TypedField;
import com.veloquix.botrunner.events.CallReceived;
import com.veloquix.botrunner.events.Ready;
import com.veloquix.botrunner.events.StringAnswerReceived;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * The same three scenarios are implemented in every language's SDK and must produce the same response
 * JSON, which is what keeps the SDKs wire-compatible with each other.
 */
class ScenarioTests {
    private static final UUID SECONDARY = UUID.fromString("00000000-0000-0000-0000-000000000003");

    @Test
    void callReceivedGreetsAndAsks() {
        Conversation conversation = Conversation.fromJson(Fixtures.read("requests/call-received.json"), "1001", "app-1", null);

        CallReceived call = assertInstanceOf(CallReceived.class, conversation.event());
        assertNull(conversation.lastAction());
        assertEquals(ChannelType.PHONE, conversation.channel());
        assertEquals("+15551230001", conversation.userNumber());
        assertEquals("+15559870000", conversation.botNumber());
        assertEquals("en-US", conversation.language());
        assertTrue(conversation.saveCustomerHistory());
        assertEquals("spring", call.SIPHeaders().get("X-Campaign"));

        conversation.variables().set("greeted", "yes");
        conversation.tags().add("inbound");
        conversation.say("greeting", "Thanks for calling Dr. Seda.").spokenMessage("Thanks for calling Dr. say-duh.");
        conversation.ask("ask-reason", "How can we help?")
                .acceptMenu(new MenuOption("1", "appointment", "booking"), new MenuOption("2", "billing"))
                .allowHelp()
                .allowWait("Take your time.", "Are you still there?", Duration.ofMinutes(2))
                .voiceTimeouts(Duration.ofSeconds(6), Duration.ofMillis(800));

        Fixtures.assertMatches("responses/call-received.json", conversation.toResponseJson());
    }

    @Test
    void chatAnswerUpdatesVariablesAndTags() {
        Conversation conversation = Conversation.fromJson(Fixtures.read("requests/chat-answer.json"), "1001", "app-1", null);

        StringAnswerReceived answer = assertInstanceOf(StringAnswerReceived.class, conversation.event());
        assertEquals("Dana", answer.value());
        assertEquals("ask-name", answer.questionName());
        assertEquals("ask-name", conversation.lastAction());
        assertEquals(ChannelType.CHAT, conversation.channel());
        assertEquals("es-MX", conversation.language());
        assertEquals(2, conversation.failures());
        assertTrue(conversation.variables().isSensitive("pin"));
        assertTrue(conversation.variables().isSharedWithAgent("customer.tier"));
        assertTrue(conversation.sender().isVerified());
        assertEquals("Dana Reyes", conversation.sender().name());
        assertEquals("A-17", conversation.sender().attribute("accountId"));
        assertEquals("webchat", conversation.sender().channel());
        assertEquals("chat-123", conversation.sender().address());
        assertEquals("https://shop.example.test/help", conversation.sender().pageUrl());
        assertEquals(2, conversation.transcript().size());
        assertEquals(Speaker.USER, conversation.transcript().get(1).speaker());
        assertEquals("Dana Reyes", conversation.customerHistory().customer().name());
        assertEquals("Asked about a late order.", conversation.customerHistory().conversations().get(0).summary());
        assertEquals(List.of("crm-key"), conversation.secretNames());
        assertEquals(List.of("prompts/support.json", "docs/returns.md"), conversation.files());
        assertEquals(2, conversation.tags().size());

        conversation.variables().set("name", answer.value());
        conversation.variables().set("customer.tier", "platinum");
        conversation.variables().set("card", "4111111111111111", VariableOption.SENSITIVE);
        conversation.variables().set("visits", 3);
        conversation.variables().remove("scratch");
        conversation.setFailures(0);
        conversation.setTimeZone("America/Chicago");
        conversation.setParkConversation(true);
        conversation.setParkingMinutes(30);
        conversation.setCustomerHistoryDetails("asked about order 42");
        conversation.expectContacts("+15551230001", "dana@example.test", "code:123456");
        conversation.tags().add("returning");
        conversation.tags().add("vip");
        conversation.tags().remove("billing");

        conversation.say("thanks", "Gracias, " + Placeholder.variable("name") + ".");
        conversation.ask("ask-topic", "¿En qué podemos ayudarte?")
                .showChoices(new Choice("order", "Mi pedido"), new Choice("other", "Otra cosa"))
                .acceptNaturalLanguage(nlp -> nlp
                        .instructions("Summarize what the customer wants in one sentence.")
                        .intents(new NLPIntent("order", "Asking about an order"), new NLPIntent("other", "Anything else"))
                        .entities(new NLPEntity("orderId").description("The order number").dataType("integer").required(true)))
                .chatTimeouts(Duration.ZERO, null);

        Fixtures.assertMatches("responses/chat-answer.json", conversation.toResponseJson());
    }

    @Test
    void readyEveryAction() {
        Conversation conversation = Conversation.fromJson(Fixtures.read("requests/ready.json"), "1001", "app-1", null);

        assertInstanceOf(Ready.class, conversation.event());
        assertEquals(SECONDARY, conversation.secondary().id());
        assertTrue(conversation.secondary().channels().phone().outbound());

        byte[] audio = {0, 1, 2, 3, (byte) 250, (byte) 251, (byte) 252, (byte) 253};

        conversation.say("say", "Hello.").channel(ChannelType.SMS).language("fr-FR").voice("voice-1").usesSSML(true)
                .connectionId(SECONDARY);
        conversation.playAudio("play", audio).repeatCount(2);
        conversation.sendDTMF("keys", "1#");
        conversation.sendSMS("text", "Your code is 1234.").toNumber("+15550001111");
        conversation.analyze("analyze", "I want to cancel")
                .instructions("Why are they calling?")
                .intents(new NLPIntent("cancel", "Wants to cancel"))
                .entities(new NLPEntity("reason").allowedValues("price", "moving"))
                .sensitive(true);
        conversation.add(new LLMChat("chat", new Prompt()
                .topic("Book an appointment for the caller.")
                .role("A friendly scheduler.")
                .documentation("We are open 9 to 5 on weekdays.")
                .maxDuration(Duration.ofSeconds(60))
                .maxTotalRounds(10)
                .maxInteractiveRounds(4)
                .tools(
                        new RequestInput(),
                        new DocumentSearch("policies", "Search office policies.").collectionName("policies").searchTags("office"),
                        new FunctionCall("findSlots", "Finds open appointment slots.")
                                .parameters(new TypedField("day", "The day to search", "string"))
                                .responseDescription("The open slots.")
                                .responseValues(new TypedField("slots", "Comma-separated times")))
                .outcomes(
                        ExpectedOutcome.values("BOOKED", "Booked", "An appointment was booked.",
                                new Field("day", "The day"), new Field("time", "The time")),
                        ExpectedOutcome.text("MESSAGE", "Message", "The caller left a message.", "The message, word for word."),
                        ExpectedOutcome.JSON("TICKET", "Ticket", "A ticket is needed.", new TypedField("priority", "low or high")),
                        ExpectedOutcome.JSON("RAW", "Raw", "Raw JSON.", "{\"type\":\"object\"}"))
                .properties(new Field("callerName", "Dana")))
                .chatName("booking")
                .initialMessage("I need an appointment")
                .maxRounds(8)
                .sensitive(true)
                .allowOmnichannel(true)
                .voice("voice-2")
                .replacements(new Replacement("Dr\\. Seda", "Dr. Seda"))
                .spokenReplacements(new Replacement("Seda", "say-duh")));
        conversation.add(new LLMOnePass("one-pass",
                new PromptFile("prompts/support.json").documentation(new DocumentationFile("docs/returns.md")),
                "Tuesday at 3"));
        conversation.answerToolCalls("tool-results", "booking",
                new ToolResult("findSlots", Map.of("slots", "15:00,16:00")),
                ToolResult.failed("lookup", "not found"));
        conversation.listen("listen", "agent", "representative").stopOnTrigger(true).interruptCurrentStep(false);
        conversation.add(new BackgroundListener("listen-key", new KeyTrigger("zero", "0")));
        conversation.stopListening("stop-listening").listenerName("listen");
        conversation.dial("dial", "+15554440002").timeout(Duration.ofSeconds(20)).presentCallerNumber(true)
                .detectAnsweringMachine(false);
        conversation.dialSkill("dial-skill", "reception").timeout(Duration.ofSeconds(25)).useQueue(true);
        conversation.connectCallToSkill("connect-call", "sales");
        conversation.connectCall("connect-call-agent", ConnectCall.agent(UUID.fromString("00000000-0000-0000-0000-000000000080")))
                .politeHangup("Sorry, the caller hung up.")
                .timeout(Duration.ofSeconds(20));
        conversation.connectCall("connect-call-location",
                ConnectCall.location(UUID.fromString("00000000-0000-0000-0000-000000000081")));
        conversation.add(new OutboundDial("call-out", "+15551230001").from("+15559870000").timeout(Duration.ofSeconds(15)));
        conversation.connect("connect").onHangup(CloseStrategy.KEEP_ALIVE_FOR_USER);
        conversation.connectWithTranslation("connect-translated", "es-MX");
        conversation.add(new CloseConnection("close-agent").connectionId(SECONDARY));
        conversation.add(new CloseChannel("close-sms", ChannelType.SMS));
        conversation.add(new ClearAudio("clear"));
        conversation.enterQueue("queue", UUID.fromString("00000000-0000-0000-0000-000000000080"))
                .updateEvery(Duration.ofSeconds(30))
                .offerCallback(true)
                .closeStrategy(CloseStrategy.KEEP_ALIVE)
                .callbackPrompts(new CallbackPrompts().offer("Want a callback in {minutes} minutes?"));
        conversation.leaveQueue("leave-queue");
        conversation.requestCallback("callback").number("+15551230001");
        conversation.transferToBot("transfer", UUID.fromString("00000000-0000-0000-0000-000000000061"))
                .reason("billing question")
                .timeout(Duration.ofSeconds(10));
        conversation.recordMessage("voicemail")
                .skillId(UUID.fromString("00000000-0000-0000-0000-000000000099"))
                .maxDuration(Duration.ofSeconds(90));
        conversation.askWithAudio("ask-audio", audio)
                .repeatCount(1)
                .acceptNumber(number -> number.minLength(4).maxLength(6).allowDecimal(true).pattern("^\\d+$").finishKey("#")
                        .mode(InputMode.KEYPAD))
                .acceptText(text -> text.minLength(1).maxLength(50).mode(InputMode.VOICE))
                .acceptYesNo()
                .allowDontKnow()
                .showYesNoButtons("Sí", "No")
                .showDatePicker(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31))
                .showTimePicker(LocalTime.of(9, 0), LocalTime.of(17, 30), Duration.ofSeconds(900))
                .showEmailField()
                .showPhoneNumberField()
                .showCallIn("+15559870000", "Keep this chat open.")
                .SMSTimeouts(Duration.ofSeconds(120), Duration.ofSeconds(5));
        conversation.end("goodbye");

        Fixtures.assertMatches("responses/ready.json", conversation.toResponseJson());
    }
}
