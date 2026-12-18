package com.reightvoid.jja.security.local;

import java.time.Instant;

/**
 * An administrator known only to JJA (never the host application's user).
 * The password is stored as a BCrypt hash; {@link #toString()} does not print it.
 */
public record LocalAdmin(
        String username,
        String passwordHash,
        Role role,
        boolean enabled,
        Instant createdAt) {

    /** ADMIN may do everything, VIEWER may only read. */
    public enum Role { ADMIN, VIEWER }

    public LocalAdmin withPasswordHash(String newHash) {
        return new LocalAdmin(username, newHash, role, enabled, createdAt);
    }

    @Override
    public String toString() {
        return "LocalAdmin[username=" + username + ", role=" + role + ", enabled=" + enabled + "]";
    }
}
