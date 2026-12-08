package com.veloquix.botrunner;

/**
 * A customer on file. {@code customIdentifier} is your own identifier for this person, when you set one.
 */
public record KnownCustomer(
        long id, String name, String customIdentifier, String phoneNumber, String email, boolean textingAllowed) {
}
