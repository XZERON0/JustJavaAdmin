package com.reightvoid.jja.exception;

/** Too many failed logins: mapped to HTTP 429 with a Retry-After header. */
public class AdminTooManyRequestsException extends RuntimeException {

    private final long retryAfterSeconds;

    public AdminTooManyRequestsException(String message, long retryAfterSeconds) {
        super(message);
        this.retryAfterSeconds = Math.max(1, retryAfterSeconds);
    }

    public long getRetryAfterSeconds() {
        return retryAfterSeconds;
    }
}
