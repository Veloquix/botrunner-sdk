package com.veloquix.botrunner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.veloquix.botrunner.events.Answer;
import com.veloquix.botrunner.events.Answerer;
import com.veloquix.botrunner.events.BotEvent;
import com.veloquix.botrunner.events.CallReceived;
import com.veloquix.botrunner.events.ChannelClosed;
import com.veloquix.botrunner.events.ConnectCallFinished;
import com.veloquix.botrunner.events.ConnectCallOutcome;
import com.veloquix.botrunner.events.ConnectionMade;
import com.veloquix.botrunner.events.ConnectionMissed;
import com.veloquix.botrunner.events.ConversationEnded;
import com.veloquix.botrunner.events.DTMFAnswerReceived;
import com.veloquix.botrunner.events.InvalidAnswerReceived;
import com.veloquix.botrunner.events.InvalidReason;
import com.veloquix.botrunner.events.ListenerTriggered;
import com.veloquix.botrunner.events.LLMComplete;
import com.veloquix.botrunner.events.LLMOutcome;
import com.veloquix.botrunner.events.LLMToolCalls;
import com.veloquix.botrunner.events.MessageRecorded;
import com.veloquix.botrunner.events.MissedReason;
import com.veloquix.botrunner.events.NLPAnalysisComplete;
import com.veloquix.botrunner.events.NLPAnswerReceived;
import com.veloquix.botrunner.events.NumericAnswerReceived;
import com.veloquix.botrunner.events.OutboundCallStarted;
import com.veloquix.botrunner.events.QueueCallbackAnswered;
import com.veloquix.botrunner.events.QueueCallbackRefusal;
import com.veloquix.botrunner.events.QueueCallbackRefused;
import com.veloquix.botrunner.events.QueueCallbackScheduled;
import com.veloquix.botrunner.events.QueueConnected;
import com.veloquix.botrunner.events.QueueEntered;
import com.veloquix.botrunner.events.QueueLeft;
import com.veloquix.botrunner.events.QueueLeftReason;
import com.veloquix.botrunner.events.SMSReceived;
import com.veloquix.botrunner.events.Stalled;
import com.veloquix.botrunner.events.StringAnswerReceived;
import com.veloquix.botrunner.events.UnknownEvent;
import com.veloquix.botrunner.events.UtteranceTranslated;
import com.veloquix.botrunner.events.ValidationFailure;
import com.veloquix.botrunner.events.YesNoAnswerReceived;
import com.veloquix.botrunner.internal.Json;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class EventTests {
    private static final List<BotEvent> EVENTS = readEvents();

    private static List<BotEvent> readEvents() {
        try {
            return List.of(Json.WIRE.readValue(Fixtures.read("events.json"), BotEvent[].class));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static <T extends BotEvent> T single(Class<T> type) {
        return EVENTS.stream().filter(type::isInstance).map(type::cast).findFirst().orElseThrow();
    }

    @Test
    void everyKnownEventIsRecognized() {
        assertEquals(49, EVENTS.size());
        assertEquals(1, EVENTS.stream().filter(UnknownEvent.class::isInstance).count());
        assertTrue(EVENTS.stream().allMatch(event -> event.type() != null && !event.type().isEmpty()));
    }

    @Test
    void everyEventTypeOfTheSdkIsCoveredByTheFixture() {
        Set<Class<?>> expected = new HashSet<>();
        collectRecords(BotEvent.class, expected);

        Set<Class<?>> seen = new HashSet<>();
        EVENTS.forEach(event -> seen.add(event.getClass()));

        assertEquals(expected, seen);
    }

    private static void collectRecords(Class<?> type, Set<Class<?>> into) {
        if (type.isRecord()) {
            into.add(type);
            return;
        }

        for (Class<?> permitted : type.getPermittedSubclasses()) {
            collectRecords(permitted, into);
        }
    }

    @Test
    void unknownEventKeepsWhatItCan() {
        UnknownEvent unknown = single(UnknownEvent.class);

        assertEquals("SomethingFromTheFuture", unknown.type());
        assertEquals(ChannelType.CHAT, unknown.channel());
        assertEquals(UUID.fromString("00000000-0000-0000-0000-000000000002"), unknown.connectionId());
        assertTrue(unknown.raw().get("shiny").booleanValue());
    }

    @Test
    void answersCarryTheirValues() {
        NumericAnswerReceived number = single(NumericAnswerReceived.class);
        assertEquals(0, new BigDecimal("42.5").compareTo(number.value()));
        assertTrue(number.usedKeypad());
        assertEquals(List.of(ValidationFailure.ABOVE_MAX_LENGTH), number.validationFailures());
        assertEquals("q", number.questionName());
        assertEquals(ChannelType.PHONE, number.channel());
        assertEquals(Instant.parse("2026-06-15T14:05:00Z"), number.timestamp().toInstant());
        assertInstanceOf(Answer.class, number);

        assertEquals("hello", single(StringAnswerReceived.class).value());
        assertTrue(single(YesNoAnswerReceived.class).value());
        assertEquals("2", single(DTMFAnswerReceived.class).key());
        assertEquals(InvalidReason.SILENCE, single(InvalidAnswerReceived.class).reason());

        NLPAnswerReceived nlp = single(NLPAnswerReceived.class);
        assertEquals("wants to cancel", nlp.reply());
        assertEquals("cancel", nlp.intent());
        assertEquals("42", nlp.entities().get("orderId"));
        assertEquals("medium", nlp.confidence().answer());
    }

    @Test
    void conversationEventsCarryTheirDetails() {
        CallReceived call = single(CallReceived.class);
        assertTrue(call.mayBeJunk());
        assertEquals("1", call.SIPHeaders().get("X-A"));
        assertEquals("billing question", call.transferredFrom().reason());

        assertEquals(Answerer.HUMAN, single(OutboundCallStarted.class).answerer());
        assertEquals("hi", single(SMSReceived.class).text());
        assertEquals(ChannelType.SMS, single(ChannelClosed.class).channel());
        assertEquals(30, single(Stalled.class).maxIdleSeconds());
        assertEquals(MissedReason.CLOSED, single(ConnectionMissed.class).reason());
        assertEquals(Answerer.NOT_CHECKED, single(ConnectionMade.class).answerer());
        assertEquals(ConnectCallOutcome.CONNECTED, single(ConnectCallFinished.class).outcome());
        assertEquals(UUID.fromString("00000000-0000-0000-0000-000000000003"), single(ConnectCallFinished.class).connectionId());
        assertEquals("supervisor", single(ListenerTriggered.class).keyword());
        assertEquals("hello", single(UtteranceTranslated.class).translation());
        assertEquals(23, single(MessageRecorded.class).seconds());

        ConversationEnded ended = single(ConversationEnded.class);
        assertTrue(ended.byUser());
        assertEquals(Instant.parse("2026-06-15T14:30:00Z"), ended.parkedUntil().toInstant());
        assertEquals(UUID.fromString("00000000-0000-0000-0000-000000000061"), ended.transferredTo());
    }

    @Test
    void queueEventsCarryTheirDetails() {
        QueueEntered entered = single(QueueEntered.class);
        assertEquals(3, entered.position());
        assertEquals(240, entered.estimatedWaitSeconds());
        assertTrue(entered.callbackOffered());

        assertEquals(QueueCallbackRefusal.INVALID_NUMBER, single(QueueCallbackRefused.class).reason());
        assertEquals(QueueLeftReason.QUEUE_FULL, single(QueueLeft.class).reason());
        assertTrue(single(QueueCallbackScheduled.class).offeredByBotRunner());
        assertEquals(2, single(QueueCallbackAnswered.class).attempt());
        assertEquals(UUID.fromString("00000000-0000-0000-0000-000000000090"), single(QueueConnected.class).agentId());
    }

    @Test
    void llmOutcomesAreFlattened() {
        List<LLMComplete> completed = EVENTS.stream().filter(LLMComplete.class::isInstance).map(LLMComplete.class::cast).toList();
        List<LLMOutcome> outcomes = completed.stream().map(LLMComplete::outcome).toList();

        assertEquals("BOOKED", outcomes.get(0).code());
        assertEquals("Tuesday", outcomes.get(0).values().get("day"));
        assertEquals("15:00", outcomes.get(0).values().get("time"));
        assertFalse(outcomes.get(0).isFailure());

        assertTrue(outcomes.get(1).isFailure());
        assertEquals("timed out", outcomes.get(1).text());

        assertEquals("{\"priority\":\"high\"}", outcomes.get(2).JSON());
        assertEquals("DONE", outcomes.get(3).code());
        assertTrue(outcomes.get(3).values().isEmpty());

        assertEquals(Speaker.LLM, completed.get(0).transcript().get(0).speaker());
        assertEquals("booking", completed.get(0).transcript().get(0).chat());

        LLMToolCalls calls = single(LLMToolCalls.class);
        assertEquals("findSlots", calls.calls().get(0).name());
        assertEquals("Tuesday", calls.calls().get(0).parameters().get("day"));

        assertEquals("billing", single(NLPAnalysisComplete.class).reply());
    }

    @Test
    void unknownEnumValuesDoNotBreakParsing() throws JsonProcessingException {
        BotEvent missed = Json.WIRE.readValue("{\"type\":\"ConnectionMissed\",\"reason\":\"SolarFlare\"}", BotEvent.class);

        assertEquals(MissedReason.UNKNOWN, assertInstanceOf(ConnectionMissed.class, missed).reason());
    }

    @Test
    void aConnectCallOutcomeThisSdkDoesNotKnowIsNeverReadAsConnected() throws JsonProcessingException {
        BotEvent finished = Json.WIRE.readValue("{\"type\":\"ConnectCallFinished\",\"outcome\":\"SolarFlare\"}", BotEvent.class);

        assertEquals(ConnectCallOutcome.UNKNOWN, assertInstanceOf(ConnectCallFinished.class, finished).outcome());
        assertNull(finished.connectionId());
    }

    @Test
    void theTypeMayComeLastAndInAnyCase() throws JsonProcessingException {
        BotEvent event = Json.WIRE.readValue("{\"text\":\"hi\",\"channel\":\"sms\",\"type\":\"smsreceived\"}", BotEvent.class);

        SMSReceived sms = assertInstanceOf(SMSReceived.class, event);
        assertEquals("hi", sms.text());
        assertEquals(ChannelType.SMS, sms.channel());
    }
}
