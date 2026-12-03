package com.reightvoid.jja.exception;

public class AdminAccessDeniedException extends RuntimeException {

    private final boolean unauthenticated;

    public AdminAccessDeniedException(String message, boolean unauthenticated) {
        super(message);
        this.unauthenticated = unauthenticated;
    }

    /** true = 401 (no login), false = 403 (logged in, not allowed). */
    public boolean isUnauthenticated() {
        return unauthenticated;
    }
}
