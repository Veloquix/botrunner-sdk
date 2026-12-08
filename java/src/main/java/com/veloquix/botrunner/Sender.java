package com.veloquix.botrunner;

import com.veloquix.botrunner.internal.WellKnown;

/**
 * Who is on the other end of a web chat, email or text conversation, refreshed from every message they
 * send. The identity members are only filled in when {@link #isVerified()} is true; everything else is
 * supplied by the sender and proves nothing about who they are.
 */
public final class Sender {
    private final Variables variables;

    Sender(Variables variables) {
        this.variables = variables;
    }

    /** True when the message carried an identity that was verified before it reached the bot. */
    public boolean isVerified() {
        return "true".equalsIgnoreCase(variables.get(WellKnown.USER_VERIFIED));
    }

    /** The verified user's id. */
    public String id() {
        return variables.get(WellKnown.USER_ID);
    }

    /** The verified user's name. */
    public String name() {
        return variables.get(WellKnown.USER_NAME);
    }

    /** The verified user's email address. */
    public String email() {
        return variables.get(WellKnown.USER_EMAIL);
    }

    /** The verified user's phone number. */
    public String phone() {
        return variables.get(WellKnown.USER_PHONE);
    }

    /** The verified user's locale. */
    public String locale() {
        return variables.get(WellKnown.USER_LOCALE);
    }

    /** One of the verified user's extra attributes, or null. */
    public String attribute(String name) {
        return variables.get(WellKnown.USER_ATTRIBUTE_PREFIX + name);
    }

    /** How the message arrived, e.g. {@code webchat}, {@code email}, {@code sms}. */
    public String channel() {
        return variables.get(WellKnown.SENDER_CHANNEL);
    }

    /** Where it came from: the email address, the phone number, or the web chat's id. */
    public String address() {
        return variables.get(WellKnown.SENDER_ADDRESS);
    }

    /** The email subject, when there is one. */
    public String subject() {
        return variables.get(WellKnown.SENDER_SUBJECT);
    }

    /** The code the person typed in before the chat opened, when the chat asked for one. */
    public String code() {
        return variables.get(WellKnown.SENDER_CODE);
    }

    /** The page the web chat was opened on, without query string. */
    public String pageUrl() {
        return variables.get(WellKnown.PAGE_URL);
    }

    /** The source of the page the web chat was opened on. */
    public String pageSource() {
        return variables.get(WellKnown.PAGE_SOURCE);
    }

    /** The path of the page the web chat was opened on. */
    public String pagePath() {
        return variables.get(WellKnown.PAGE_PATH);
    }
}
