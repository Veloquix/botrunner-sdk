package com.veloquix.botrunner.internal;

/** Who a verified webhook call is for. */
public record Caller(String accountId, String applicationId) {
}
