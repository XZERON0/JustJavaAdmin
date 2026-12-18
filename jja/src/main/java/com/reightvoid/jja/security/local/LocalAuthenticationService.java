package com.reightvoid.jja.security.local;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import com.reightvoid.jja.exception.AdminAccessDeniedException;
import com.reightvoid.jja.exception.AdminTooManyRequestsException;

/**
 * Login, sessions and brute-force protection of LOCAL mode.
 *
 * Sessions live in memory under a random 256-bit token; only a SHA-256 digest of the
 * token is kept as the map key. Administrator accounts survive a restart (they are in
 * the repository), sessions intentionally do not.
 */
public class LocalAuthenticationService {

    /** Settings that do not depend on Spring. */
    public record Settings(Duration idleTimeout, Duration maxAge, int maxFailedAttempts, Duration lockDuration) {
        public static Settings defaults() {
            return new Settings(Duration.ofMinutes(30), Duration.ofHours(12), 5, Duration.ofMinutes(5));
        }
    }

    /** What a valid session looks like to the rest of JJA. */
    public record SessionView(String username, LocalAdmin.Role role, String csrfToken) {}

    /** Result of a successful login. The token goes into the cookie, nowhere else. */
    public record LoginResult(String token, SessionView session) {}

    private static final class Session {
        final String username;
        final String csrfToken;
        final Instant createdAt;
        volatile Instant lastAccess;

        Session(String username, String csrfToken, Instant now) {
            this.username = username;
            this.csrfToken = csrfToken;
            this.createdAt = now;
            this.lastAccess = now;
        }
    }

    private static final String BAD_CREDENTIALS = "Invalid username or password";

    private final LocalAdminService admins;
    private final Settings settings;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();
    private final LoginAttemptTracker attempts;
    private final Map<String, Session> sessions = new ConcurrentHashMap<>();
    private final String dummyHash;

    public LocalAuthenticationService(LocalAdminService admins, Settings settings) {
        this(admins, settings, Clock.systemUTC());
    }

    public LocalAuthenticationService(LocalAdminService admins, Settings settings, Clock clock) {
        this.admins = admins;
        this.settings = settings;
        this.clock = clock;
        this.attempts = new LoginAttemptTracker(settings.maxFailedAttempts(), settings.lockDuration(), clock);
        this.dummyHash = admins.dummyHash();
    }

    /**
     * @throws AdminTooManyRequestsException when the account/address is locked
     * @throws AdminAccessDeniedException    (401) for any wrong username or password; the
     *                                       message never says which of the two was wrong
     */
    public LoginResult login(String username, String password, String clientIp) {
        String ip = clientIp == null ? "unknown" : clientIp;
        String user = username == null ? "" : username;

        Duration locked = attempts.lockedFor(user, ip);
        if (locked != null) {
            throw new AdminTooManyRequestsException(
                    "Too many failed attempts. Try again later.", locked.toSeconds() + 1);
        }

        Optional<LocalAdmin> found = admins.find(user);
        boolean ok;
        if (found.isPresent() && found.get().enabled()) {
            ok = admins.passwordMatches(found.get(), password);
        } else {
            // same amount of work as for a real account: no user enumeration by timing
            admins.encoder().matches(password == null ? "" : password, dummyHash);
            ok = false;
        }

        if (!ok) {
            attempts.recordFailure(user, ip);
            throw new AdminAccessDeniedException(BAD_CREDENTIALS, true);
        }

        attempts.recordSuccess(user, ip);
        purgeExpired();
        LocalAdmin admin = found.get();
        String token = newToken();
        Session session = new Session(admin.username(), newToken(), clock.instant());
        sessions.put(digest(token), session);
        return new LoginResult(token, new SessionView(admin.username(), admin.role(), session.csrfToken));
    }

    /** Returns the live session for the cookie token, refreshing its idle timer. */
    public Optional<SessionView> resolve(String token) {
        if (token == null || token.isEmpty()) {
            return Optional.empty();
        }
        String key = digest(token);
        Session s = sessions.get(key);
        if (s == null) {
            return Optional.empty();
        }
        Instant now = clock.instant();
        if (expired(s, now)) {
            sessions.remove(key);
            return Optional.empty();
        }
        Optional<LocalAdmin> admin = admins.find(s.username);
        if (admin.isEmpty() || !admin.get().enabled()) {
            sessions.remove(key);
            return Optional.empty();
        }
        s.lastAccess = now;
        return Optional.of(new SessionView(admin.get().username(), admin.get().role(), s.csrfToken));
    }

    public void logout(String token) {
        if (token != null && !token.isEmpty()) {
            sessions.remove(digest(token));
        }
    }

    /** Ends every session of a user (after a password change). */
    public void invalidateAll(String username) {
        String key = FileLocalAdminRepository.normalize(username);
        sessions.values().removeIf(s -> s.username.equals(key));
    }

    public LocalAdminService admins() {
        return admins;
    }

    int activeSessions() {
        return sessions.size();
    }

    // ---- internals ----

    private boolean expired(Session s, Instant now) {
        return s.lastAccess.plus(settings.idleTimeout()).isBefore(now)
                || s.createdAt.plus(settings.maxAge()).isBefore(now);
    }

    private void purgeExpired() {
        Instant now = clock.instant();
        sessions.values().removeIf(s -> expired(s, now));
    }

    private String newToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String digest(String token) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
