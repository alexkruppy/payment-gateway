package com.alexkruppy.gateway.application.port.out;

/**
 * Thrown when a PSP cannot be reached or fails in a way that makes retrying or
 * failing over to another provider reasonable.
 */
public class PspUnavailableException extends RuntimeException {

    public PspUnavailableException(String message) {
        super(message);
    }

    public PspUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
