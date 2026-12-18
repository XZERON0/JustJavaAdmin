package com.reightvoid.jja.dto;

/**
 * Public answer of GET /api/auth/status: lets the UI decide whether to show a login
 * screen before it calls anything protected. csrfToken is only set for a live LOCAL session.
 */
public record AuthStatus(
        String mode,
        boolean loginRequired,
        boolean authenticated,
        String user,
        String role,
        String csrfToken) {}
