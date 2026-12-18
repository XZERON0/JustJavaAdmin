package com.reightvoid.jja.security.local;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Brute-force protection. Failures are counted per (username, client address) and,
 * with a higher threshold, per username alone, so one noisy address cannot lock the
 * real administrator out, while a distributed guessing attack is still slowed down.
 */
class LoginAttemptTracker {

    private static final int MAX_ENTRIES = 10_000;
    private static final int USERNAME_FACTOR = 4;

    private static final class Entry {
        int failures;
        Instant lastFailure;
        Instant lockedUntil;
    }

    private final Map<String, Entry> entries = new ConcurrentHashMap<>();
    private final int maxFailures;
    private final Duration lockDuration;
    private final Clock clock;

    LoginAttemptTracker(int maxFailures, Duration lockDuration, Clock clock) {
        this.maxFailures = Math.max(1, maxFailures);
        this.lockDuration = lockDuration;
        this.clock = clock;
    }

    /** Remaining lock time, or null when the login may proceed. */
    Duration lockedFor(String username, String ip) {
        Duration a = remaining(pairKey(username, ip));
        Duration b = remaining(userKey(username));
        if (a == null) {
            return b;
        }
        if (b == null) {
            return a;
        }
        return a.compareTo(b) >= 0 ? a : b;
    }

    void recordFailure(String username, String ip) {
        prune();
        fail(pairKey(username, ip), maxFailures);
        fail(userKey(username), maxFailures * USERNAME_FACTOR);
    }

    void recordSuccess(String username, String ip) {
        entries.remove(pairKey(username, ip));
        entries.remove(userKey(username));
    }

    private Duration remaining(String key) {
        Entry e = entries.get(key);
        if (e == null) {
            return null;
        }
        synchronized (e) {
            if (e.lockedUntil == null) {
                return null;
            }
            Duration left = Duration.between(clock.instant(), e.lockedUntil);
            return left.isNegative() || left.isZero() ? null : left;
        }
    }

    private void fail(String key, int threshold) {
        Entry e = entries.computeIfAbsent(key, k -> new Entry());
        synchronized (e) {
            Instant now = clock.instant();
            boolean stale = e.lastFailure != null && e.lastFailure.plus(lockDuration).isBefore(now)
                    && (e.lockedUntil == null || e.lockedUntil.isBefore(now));
            if (stale) {
                e.failures = 0;
                e.lockedUntil = null;
            }
            e.failures++;
            e.lastFailure = now;
            if (e.failures >= threshold) {
                e.lockedUntil = now.plus(lockDuration);
                e.failures = 0;
            }
        }
    }

    private void prune() {
        if (entries.size() < MAX_ENTRIES) {
            return;
        }
        Instant now = clock.instant();
        for (Iterator<Map.Entry<String, Entry>> it = entries.entrySet().iterator(); it.hasNext();) {
            Entry e = it.next().getValue();
            synchronized (e) {
                boolean unlocked = e.lockedUntil == null || e.lockedUntil.isBefore(now);
                boolean old = e.lastFailure == null || e.lastFailure.plus(lockDuration).isBefore(now);
                if (unlocked && old) {
                    it.remove();
                }
            }
        }
        if (entries.size() >= MAX_ENTRIES) {
            entries.clear(); // under a flood, forgetting is better than running out of memory
        }
    }

    private static String pairKey(String username, String ip) {
        return "p|" + FileLocalAdminRepository.normalize(username) + "|" + ip;
    }

    private static String userKey(String username) {
        return "u|" + FileLocalAdminRepository.normalize(username);
    }
}
