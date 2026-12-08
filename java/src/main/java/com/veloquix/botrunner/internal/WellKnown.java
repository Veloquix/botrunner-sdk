package com.veloquix.botrunner.internal;

import java.util.UUID;

/** Variable names and constants BotRunner gives special meaning to. */
public final class WellKnown {
    public static final String DEFAULT_LANGUAGE = "en-US";
    public static final String AUDIO_FORMAT = "Raw16bit8kPCM";
    public static final String LLM_FAILURE_CODE = "FAILURE";
    public static final UUID EMPTY_ID = new UUID(0L, 0L);

    public static final String CURRENT_LANGUAGE = "CurrentLanguage";
    public static final String FAILURE_COUNT = "FailureCount";
    public static final String SAVE_CUSTOMER_HISTORY = "SaveCustomerHistory";
    public static final String CUSTOMER_HISTORY_DETAILS = "CustomerHistoryDetails";
    public static final String PARK_CONVERSATION = "ParkConversation";
    public static final String PARKING_MINUTES = "ParkingMinutes";
    public static final String EXPECTED_CONTACTS = "ExpectedContacts";
    public static final String TIME_ZONE = "TimeZone";

    public static final String USER_VERIFIED = "user.verified";
    public static final String USER_ID = "user.id";
    public static final String USER_NAME = "user.name";
    public static final String USER_EMAIL = "user.email";
    public static final String USER_PHONE = "user.phone";
    public static final String USER_LOCALE = "user.locale";
    public static final String USER_ATTRIBUTE_PREFIX = "user.attr.";

    public static final String SENDER_CHANNEL = "omni.channel";
    public static final String SENDER_ADDRESS = "omni.from";
    public static final String SENDER_SUBJECT = "omni.subject";
    public static final String SENDER_CODE = "omni.code";
    public static final String PAGE_URL = "omni.url";
    public static final String PAGE_SOURCE = "omni.source";
    public static final String PAGE_PATH = "omni.path";

    private WellKnown() {
    }
}
