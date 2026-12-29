package com.veloquix.botrunner;

/** Veloquix did not start the call, or could not be reached. The message says which and why. */
public class OutboundCallException extends BotRunnerException {
    private static final long serialVersionUID = 1L;

    private final Integer status;

    /** Creates the exception with a message, for a call that was never sent. */
    public OutboundCallException(String message) {
        this(message, null, null);
    }

    /** Creates the exception with a message and the HTTP status Veloquix answered with. */
    public OutboundCallException(String message, Integer status) {
        this(message, status, null);
    }

    /** Creates the exception with a message, the HTTP status when there was one, and the error that caused it. */
    public OutboundCallException(String message, Integer status, Throwable cause) {
        super(message, cause);
        this.status = status;
    }

    /** Returns the HTTP status Veloquix answered with, or null when it did not answer. */
    public Integer status() {
        return status;
    }
}
