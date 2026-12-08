package com.veloquix.botrunner;

/** Thrown when the SDK is misconfigured or BotRunner refuses a request. */
public class BotRunnerException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    /** Creates the exception with a message. */
    public BotRunnerException(String message) {
        super(message);
    }

    /** Creates the exception with a message and the error that caused it. */
    public BotRunnerException(String message, Throwable cause) {
        super(message, cause);
    }
}
