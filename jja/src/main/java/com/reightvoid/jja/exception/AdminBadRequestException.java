package com.reightvoid.jja.exception;

import java.util.Map;

/** Invalid input. fieldErrors maps field name to a human-readable message. */
public class AdminBadRequestException extends RuntimeException {

    private final Map<String, String> fieldErrors;

    public AdminBadRequestException(String message) {
        this(message, Map.of());
    }

    public AdminBadRequestException(String message, Map<String, String> fieldErrors) {
        super(message);
        this.fieldErrors = Map.copyOf(fieldErrors);
    }

    public Map<String, String> getFieldErrors() {
        return fieldErrors;
    }
}
