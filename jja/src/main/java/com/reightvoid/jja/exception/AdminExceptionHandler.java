package com.reightvoid.jja.exception;

import java.lang.reflect.Method;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.reightvoid.jja.controller.AdminAuthController;
import com.reightvoid.jja.controller.AdminController;
import com.reightvoid.jja.dto.ApiError;

import jakarta.persistence.PersistenceException;

/**
 * Error mapping for the admin API only (does not touch the host app's controllers).
 *
 * Note: this is an MVC-level handler. Errors raised earlier, inside the host application's
 * Spring Security filter chain, never reach it and are answered by the host's own
 * AuthenticationEntryPoint / AccessDeniedHandler; the UI copes with both.
 */
@RestControllerAdvice(assignableTypes = { AdminController.class, AdminAuthController.class })
public class AdminExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(AdminExceptionHandler.class);

    @ExceptionHandler(AdminNotFoundException.class)
    public ResponseEntity<ApiError> notFound(AdminNotFoundException e) {
        return body(HttpStatus.NOT_FOUND, e.getMessage(), Map.of());
    }

    @ExceptionHandler(AdminBadRequestException.class)
    public ResponseEntity<ApiError> badRequest(AdminBadRequestException e) {
        return body(HttpStatus.BAD_REQUEST, e.getMessage(), e.getFieldErrors());
    }

    @ExceptionHandler(AdminAccessDeniedException.class)
    public ResponseEntity<ApiError> denied(AdminAccessDeniedException e) {
        return body(e.isUnauthenticated() ? HttpStatus.UNAUTHORIZED : HttpStatus.FORBIDDEN,
                e.getMessage(), Map.of());
    }

    @ExceptionHandler(AdminTooManyRequestsException.class)
    public ResponseEntity<ApiError> tooMany(AdminTooManyRequestsException e) {
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header("Retry-After", String.valueOf(e.getRetryAfterSeconds()))
                .body(new ApiError(HttpStatus.TOO_MANY_REQUESTS.value(), e.getMessage(), Map.of()));
    }

    @ExceptionHandler(org.springframework.http.converter.HttpMessageNotReadableException.class)
    public ResponseEntity<ApiError> unreadable(Exception e) {
        return body(HttpStatus.BAD_REQUEST, "Request body is not valid JSON", Map.of());
    }

    @ExceptionHandler(org.springframework.beans.TypeMismatchException.class)
    public ResponseEntity<ApiError> typeMismatch(Exception e) {
        return body(HttpStatus.BAD_REQUEST, "Invalid request parameter", Map.of());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> other(Exception e) {
        if (e instanceof org.springframework.web.ErrorResponse er) { // Spring MVC's own 4xx
            HttpStatus status = HttpStatus.resolve(er.getStatusCode().value());
            return body(status == null ? HttpStatus.BAD_REQUEST : status, e.getMessage(), Map.of());
        }
        // Bean Validation (optional dependency, so matched by name)
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t.getClass().getName().endsWith("ConstraintViolationException")
                    && t.getClass().getName().startsWith("jakarta.validation")) {
                return body(HttpStatus.BAD_REQUEST, "Validation failed", violations(t));
            }
        }
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof DataAccessException || t instanceof PersistenceException) {
                log.debug("JJA: database rejected the operation", e);
                return body(HttpStatus.CONFLICT,
                        "The database rejected this change (unique, foreign key or not-null constraint)",
                        Map.of());
            }
        }
        log.error("JJA: unexpected error", e);
        return body(HttpStatus.INTERNAL_SERVER_ERROR, "Unexpected error", Map.of());
    }

    private Map<String, String> violations(Throwable t) {
        Map<String, String> out = new LinkedHashMap<>();
        try {
            Method m = t.getClass().getMethod("getConstraintViolations");
            Object result = m.invoke(t);
            if (result instanceof Collection<?> items) {
                for (Object v : items) {
                    Object path = v.getClass().getMethod("getPropertyPath").invoke(v);
                    Object msg = v.getClass().getMethod("getMessage").invoke(v);
                    out.put(String.valueOf(path), String.valueOf(msg));
                }
            }
        } catch (ReflectiveOperationException ignored) {
            // fall through with whatever we have
        }
        return out;
    }

    private ResponseEntity<ApiError> body(HttpStatus status, String message, Map<String, String> fields) {
        return ResponseEntity.status(status).body(new ApiError(status.value(), message, fields));
    }
}
