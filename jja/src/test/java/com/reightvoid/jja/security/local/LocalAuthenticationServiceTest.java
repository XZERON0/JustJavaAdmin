package com.reightvoid.jja.security.local;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import com.reightvoid.jja.exception.AdminAccessDeniedException;
import com.reightvoid.jja.exception.AdminBadRequestException;
import com.reightvoid.jja.exception.AdminTooManyRequestsException;

class LocalAuthenticationServiceTest {

    static class MutableClock extends Clock {
        Instant now = Instant.parse("2026-12-18T10:00:00Z");
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
        void advance(Duration d) { now = now.plus(d); }
    }

    private static final String PASSWORD = "correct-horse-1";

    @TempDir Path dir;
    MutableClock clock;
    Path store;
    LocalAdminService admins;
    LocalAuthenticationService auth;

    @BeforeEach
    void setUp() {
        clock = new MutableClock();
        store = dir.resolve("jja/local-admins.tsv");
        admins = new LocalAdminService(new FileLocalAdminRepository(store), new BCryptPasswordEncoder(4), clock);
        admins.create("admin", PASSWORD, LocalAdmin.Role.ADMIN);
        auth = new LocalAuthenticationService(admins,
                new LocalAuthenticationService.Settings(Duration.ofMinutes(30), Duration.ofHours(12), 3, Duration.ofMinutes(5)),
                clock);
    }

    @Test
    void administratorCanLogIn() {
        var result = auth.login("admin", PASSWORD, "10.0.0.1");
        assertThat(auth.resolve(result.token())).isPresent();
        assertThat(result.session().role()).isEqualTo(LocalAdmin.Role.ADMIN);
    }

    @Test
    void wrongPasswordIsRejectedWith401() {
        assertThatThrownBy(() -> auth.login("admin", "wrong-password-1", "10.0.0.1"))
                .isInstanceOfSatisfying(AdminAccessDeniedException.class, e -> assertThat(e.isUnauthenticated()).isTrue());
    }

    @Test
    void unknownUserGetsTheSameMessageAsWrongPassword() {
        String unknown = org.junit.jupiter.api.Assertions.assertThrows(AdminAccessDeniedException.class,
                () -> auth.login("nobody", "whatever-123", "10.0.0.1")).getMessage();
        String wrong = org.junit.jupiter.api.Assertions.assertThrows(AdminAccessDeniedException.class,
                () -> auth.login("admin", "whatever-123", "10.0.0.1")).getMessage();
        assertThat(unknown).isEqualTo(wrong);
    }

    @Test
    void passwordIsStoredOnlyAsHash() throws Exception {
        String content = Files.readString(store);
        assertThat(content).doesNotContain(PASSWORD).contains("$2");
    }

    @Test
    void accountSurvivesRestartButSessionsDoNot() {
        var result = auth.login("admin", PASSWORD, "10.0.0.1");

        var restartedAdmins = new LocalAdminService(new FileLocalAdminRepository(store), new BCryptPasswordEncoder(4), clock);
        var restarted = new LocalAuthenticationService(restartedAdmins, LocalAuthenticationService.Settings.defaults(), clock);

        assertThat(restarted.resolve(result.token())).isEmpty();
        assertThat(restarted.login("admin", PASSWORD, "10.0.0.1").token()).isNotBlank();
    }

    @Test
    void repeatedFailuresLockTheAccountForThatAddress() {
        for (int i = 0; i < 3; i++) {
            assertThatThrownBy(() -> auth.login("admin", "wrong-password-1", "6.6.6.6"))
                    .isInstanceOf(AdminAccessDeniedException.class);
        }
        assertThatThrownBy(() -> auth.login("admin", PASSWORD, "6.6.6.6"))
                .isInstanceOfSatisfying(AdminTooManyRequestsException.class,
                        e -> assertThat(e.getRetryAfterSeconds()).isPositive());
        // the legitimate administrator on another address is not locked out
        assertThat(auth.login("admin", PASSWORD, "10.0.0.1")).isNotNull();
        // the lock expires
        clock.advance(Duration.ofMinutes(6));
        assertThat(auth.login("admin", PASSWORD, "6.6.6.6")).isNotNull();
    }

    @Test
    void sessionExpiresWhenIdle() {
        var result = auth.login("admin", PASSWORD, "10.0.0.1");
        clock.advance(Duration.ofMinutes(31));
        assertThat(auth.resolve(result.token())).isEmpty();
    }

    @Test
    void sessionExpiresAfterMaxAgeEvenIfActive() {
        var result = auth.login("admin", PASSWORD, "10.0.0.1");
        for (int i = 0; i < 30; i++) {
            clock.advance(Duration.ofMinutes(29));
            auth.resolve(result.token());
        }
        assertThat(auth.resolve(result.token())).isEmpty();
    }

    @Test
    void logoutEndsTheSession() {
        var result = auth.login("admin", PASSWORD, "10.0.0.1");
        auth.logout(result.token());
        assertThat(auth.resolve(result.token())).isEmpty();
    }

    @Test
    void changingThePasswordIsPossibleAndEndsSessions() {
        var result = auth.login("admin", PASSWORD, "10.0.0.1");
        admins.changePassword("admin", PASSWORD, "brand-new-password-2");
        auth.invalidateAll("admin");
        assertThat(auth.resolve(result.token())).isEmpty();
        assertThat(auth.login("admin", "brand-new-password-2", "10.0.0.1")).isNotNull();
        assertThatThrownBy(() -> auth.login("admin", PASSWORD, "10.0.0.1")).isInstanceOf(AdminAccessDeniedException.class);
    }

    @Test
    void weakOrOverlongInputIsRejected() {
        assertThatThrownBy(() -> admins.create("ok-name", "short", LocalAdmin.Role.ADMIN))
                .isInstanceOf(AdminBadRequestException.class);
        assertThatThrownBy(() -> admins.create("ok-name", "x".repeat(80), LocalAdmin.Role.ADMIN))
                .isInstanceOf(AdminBadRequestException.class);
        assertThatThrownBy(() -> admins.create("bad\tname", "long-enough-pass", LocalAdmin.Role.ADMIN))
                .isInstanceOf(AdminBadRequestException.class);
    }

    @Test
    void toStringNeverContainsTheHash() {
        assertThat(admins.find("admin").orElseThrow().toString()).doesNotContain("$2");
    }
}
