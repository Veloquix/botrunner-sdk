package com.veloquix.botrunner.events;

import com.veloquix.botrunner.ChannelType;
import java.util.UUID;

/**
 * Something that happened in the conversation: the reason BotRunner is calling your bot. Switch on the
 * concrete type to decide what to do next.
 */
public sealed interface BotEvent permits Answer,
        InvalidAnswerReceived, CallReceived, OutboundCallStarted, SMSReceived, MessageReceived,
        Ready, Stalled, NoAudioDetected, SystemFailure, ChannelClosed, ConversationEnded,
        ConversationAbandoned, ConversationResumed, UserDisconnected, UserReconnected,
        MessageRecorded, ConnectionMissed, ConnectionMade, ConnectionClosed, ConnectionsJoined,
        ConnectCallFinished, TransferStarted, ListenerTriggered, ListenerStopped, UtteranceTranslated,
        TranslationStopped, QueueEntered, QueueUpdate, QueueCallbackScheduled,
        QueueCallbackRefused, QueueCallbackAnswered, QueueConnected, QueueLeft, LLMComplete,
        LLMToolCalls, NLPAnalysisComplete, UnknownEvent {
    /** BotRunner's name for the event, e.g. {@code CallReceived}. */
    String type();

    /** The connection the event happened on; null when it is not tied to one. */
    UUID connectionId();

    /** The channel the event happened on; null when it is not tied to one. */
    ChannelType channel();
}
