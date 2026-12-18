package com.reightvoid.jja.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * jja.* configuration properties.
 */
@ConfigurationProperties(prefix = "jja")
public class JjaProperties {

    /** Turns the whole admin off. */
    private boolean enabled = true;

    /** URL prefix of the admin. API lives at {basePath}/api, UI at {basePath}/. */
    private String basePath = "/admin";

    /** Title shown in the UI. */
    private String title = "Just Java Admin";

    private int defaultPageSize = 25;

    private int maxPageSize = 200;

    private final Security security = new Security();

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getBasePath() {
        String p = basePath == null ? "" : basePath.trim();
        if (p.isEmpty() || p.equals("/")) {
            return "";
        }
        if (!p.startsWith("/")) {
            p = "/" + p;
        }
        return p.endsWith("/") ? p.substring(0, p.length() - 1) : p;
    }

    public void setBasePath(String basePath) {
        this.basePath = basePath;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public int getDefaultPageSize() {
        return defaultPageSize;
    }

    public void setDefaultPageSize(int defaultPageSize) {
        this.defaultPageSize = defaultPageSize;
    }

    public int getMaxPageSize() {
        return maxPageSize;
    }

    public void setMaxPageSize(int maxPageSize) {
        this.maxPageSize = maxPageSize;
    }

    public Security getSecurity() {
        return security;
    }

    /** How the admin decides who may use it. */
    public enum Mode {
        /** Use the host application's Spring Security (default). */
        EXTERNAL,
        /** JJA's own administrators, stored outside the application's user tables. */
        LOCAL,
        /** No JJA-level checks. Development / testing only. */
        DISABLED
    }

    public static class Security {

        /**
         * EXTERNAL - host application's Spring Security (default).
         * LOCAL - JJA-managed administrators and sessions.
         * DISABLED - JJA performs no authorization (development only).
         * Unknown values fail the startup; there is no silent fallback.
         */
        private Mode mode = Mode.EXTERNAL;

        /** Role required in EXTERNAL mode. Blank = any authenticated user. */
        private String requiredRole = "ADMIN";

        private final Local local = new Local();

        public Mode getMode() {
            return mode;
        }

        public void setMode(Mode mode) {
            if (mode == null) {
                throw new IllegalArgumentException(
                        "jja.security.mode must not be blank: use EXTERNAL, LOCAL or DISABLED");
            }
            this.mode = mode;
        }

        public String getRequiredRole() {
            return requiredRole;
        }

        public void setRequiredRole(String requiredRole) {
            this.requiredRole = requiredRole;
        }

        public Local getLocal() {
            return local;
        }

        /** Settings of LOCAL mode (jja.security.local.*). */
        public static class Local {

            /** File with admins and BCrypt hashes. Default: ${user.home}/.jja/local-admins.tsv */
            private String storagePath;

            /** Session is dropped after this much inactivity. */
            private Duration sessionTimeout = Duration.ofMinutes(30);

            /** Hard session lifetime, regardless of activity. */
            private Duration sessionMaxAge = Duration.ofHours(12);

            /** Consecutive failed logins before the account/IP pair is locked. */
            private int maxFailedAttempts = 5;

            /** How long a lock lasts. */
            private Duration lockDuration = Duration.ofMinutes(5);

            /** BCrypt cost factor (4-31). */
            private int bcryptStrength = 12;

            /** Name of the session cookie. */
            private String cookieName = "JJA_SESSION";

            /** Secure flag of the cookie. null = set when the request itself is HTTPS. */
            private Boolean cookieSecure;

            private final InitialAdmin initialAdmin = new InitialAdmin();

            public String getStoragePath() { return storagePath; }
            public void setStoragePath(String storagePath) { this.storagePath = storagePath; }
            public Duration getSessionTimeout() { return sessionTimeout; }
            public void setSessionTimeout(Duration sessionTimeout) { this.sessionTimeout = sessionTimeout; }
            public Duration getSessionMaxAge() { return sessionMaxAge; }
            public void setSessionMaxAge(Duration sessionMaxAge) { this.sessionMaxAge = sessionMaxAge; }
            public int getMaxFailedAttempts() { return maxFailedAttempts; }
            public void setMaxFailedAttempts(int maxFailedAttempts) { this.maxFailedAttempts = maxFailedAttempts; }
            public Duration getLockDuration() { return lockDuration; }
            public void setLockDuration(Duration lockDuration) { this.lockDuration = lockDuration; }
            public int getBcryptStrength() { return bcryptStrength; }
            public void setBcryptStrength(int bcryptStrength) { this.bcryptStrength = bcryptStrength; }
            public String getCookieName() { return cookieName; }
            public void setCookieName(String cookieName) { this.cookieName = cookieName; }
            public Boolean getCookieSecure() { return cookieSecure; }
            public void setCookieSecure(Boolean cookieSecure) { this.cookieSecure = cookieSecure; }
            public InitialAdmin getInitialAdmin() { return initialAdmin; }
        }

        /** First administrator, created only while the store is empty. */
        public static class InitialAdmin {

            private String username = "admin";

            /**
             * Password of the first administrator. If empty, a random one is generated and
             * written to a 0600 file next to the store (never to the log).
             * Prefer an environment variable: JJA_SECURITY_LOCAL_INITIAL_ADMIN_PASSWORD.
             */
            private String password;

            public String getUsername() { return username; }
            public void setUsername(String username) { this.username = username; }
            public String getPassword() { return password; }
            public void setPassword(String password) { this.password = password; }
        }
    }
}
