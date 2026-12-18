package com.reightvoid.jja.security.local;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Reads and writes the session cookie: HttpOnly, SameSite=Strict, scoped to the admin
 * base path and Secure whenever the request came over HTTPS (or when forced).
 */
public class LocalSessionCookies {

    /** Header that must carry the CSRF token on every state-changing request. */
    public static final String CSRF_HEADER = "X-JJA-CSRF";

    private final String name;
    private final String path;
    private final Boolean secure;

    public LocalSessionCookies(String name, String basePath, Boolean secure) {
        this.name = name == null || name.isBlank() ? "JJA_SESSION" : name;
        this.path = basePath == null || basePath.isEmpty() ? "/" : basePath;
        this.secure = secure;
    }

    /** Constant-time comparison of the CSRF header with the session's token. */
    public static boolean csrfMatches(HttpServletRequest request, String expected) {
        String sent = request == null ? null : request.getHeader(CSRF_HEADER);
        if (sent == null || expected == null) {
            return false;
        }
        return MessageDigest.isEqual(sent.getBytes(StandardCharsets.UTF_8), expected.getBytes(StandardCharsets.UTF_8));
    }

    public String read(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie c : cookies) {
            if (name.equals(c.getName())) {
                return c.getValue();
            }
        }
        return null;
    }

    public void write(HttpServletRequest request, HttpServletResponse response, String token) {
        add(request, response, token, null);
    }

    public void clear(HttpServletRequest request, HttpServletResponse response) {
        add(request, response, "", Duration.ZERO);
    }

    private void add(HttpServletRequest request, HttpServletResponse response, String value, Duration maxAge) {
        ResponseCookie.ResponseCookieBuilder b = ResponseCookie.from(name, value)
                .httpOnly(true)
                .secure(secure != null ? secure : request.isSecure())
                .sameSite("Strict")
                .path(path);
        if (maxAge != null) {
            b.maxAge(maxAge); // session cookie otherwise: gone when the browser closes
        }
        response.addHeader(HttpHeaders.SET_COOKIE, b.build().toString());
    }
}
