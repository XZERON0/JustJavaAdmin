package com.reightvoid.jja.config;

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

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }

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
    public void setBasePath(String basePath) { this.basePath = basePath; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public int getDefaultPageSize() { return defaultPageSize; }
    public void setDefaultPageSize(int defaultPageSize) { this.defaultPageSize = defaultPageSize; }

    public int getMaxPageSize() { return maxPageSize; }
    public void setMaxPageSize(int maxPageSize) { this.maxPageSize = maxPageSize; }

    public Security getSecurity() { return security; }

    public static class Security {

        /**
         * Role required to use the admin when Spring Security is on the classpath.
         * Blank = any authenticated user is allowed.
         */
        private String requiredRole = "ADMIN";

        public String getRequiredRole() { return requiredRole; }
        public void setRequiredRole(String requiredRole) { this.requiredRole = requiredRole; }
    }
}
