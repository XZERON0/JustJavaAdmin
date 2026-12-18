package com.reightvoid.jja.security.local;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.reightvoid.jja.security.AdminAccessPolicy.Decision;
import com.reightvoid.jja.security.AdminOperation;

import jakarta.servlet.http.Cookie;

class LocalAdminAccessPolicyTest {

    @TempDir Path dir;
    LocalAuthenticationService auth;
    LocalSessionCookies cookies;
    LocalAdminAccessPolicy policy;
    String adminToken, adminCsrf, viewerToken, viewerCsrf;

    @BeforeEach
    void setUp() {
        var admins = new LocalAdminService(new FileLocalAdminRepository(dir.resolve("a.tsv")), new BCryptPasswordEncoder(4));
        admins.create("admin", "correct-horse-1", LocalAdmin.Role.ADMIN);
        admins.create("viewer", "correct-horse-2", LocalAdmin.Role.VIEWER);
        auth = new LocalAuthenticationService(admins, LocalAuthenticationService.Settings.defaults());
        cookies = new LocalSessionCookies("JJA_SESSION", "/admin", false);
        policy = new LocalAdminAccessPolicy(auth, cookies);
        var a = auth.login("admin", "correct-horse-1", "1.1.1.1");
        var v = auth.login("viewer", "correct-horse-2", "1.1.1.1");
        adminToken = a.token(); adminCsrf = a.session().csrfToken();
        viewerToken = v.token(); viewerCsrf = v.session().csrfToken();
    }

    @AfterEach
    void clear() {
        RequestContextHolder.resetRequestAttributes();
    }

    private void request(String token, String csrf) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        if (token != null) {
            request.setCookies(new Cookie("JJA_SESSION", token));
        }
        if (csrf != null) {
            request.addHeader(LocalSessionCookies.CSRF_HEADER, csrf);
        }
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    @Test
    void noRequestOrNoCookieIsUnauthenticated() {
        assertThat(policy.decide(AdminOperation.VIEW, null)).isEqualTo(Decision.UNAUTHENTICATED); // no request at all
        request(null, null);
        assertThat(policy.decide(AdminOperation.VIEW, null)).isEqualTo(Decision.UNAUTHENTICATED);
        request("forged-token", null);
        assertThat(policy.decide(AdminOperation.VIEW, null)).isEqualTo(Decision.UNAUTHENTICATED);
    }

    @Test
    void adminMayReadWithoutCsrfToken() {
        request(adminToken, null);
        assertThat(policy.decide(AdminOperation.VIEW, null)).isEqualTo(Decision.ALLOW);
        assertThat(policy.currentUser()).isEqualTo("admin");
    }

    @Test
    void adminNeedsTheCsrfTokenToWrite() {
        request(adminToken, null);
        assertThat(policy.decide(AdminOperation.UPDATE, null)).isEqualTo(Decision.FORBIDDEN);
        request(adminToken, "wrong");
        assertThat(policy.decide(AdminOperation.DELETE, null)).isEqualTo(Decision.FORBIDDEN);
        request(adminToken, adminCsrf);
        assertThat(policy.decide(AdminOperation.CREATE, null)).isEqualTo(Decision.ALLOW);
    }

    @Test
    void viewerCanReadButNotWrite() {
        request(viewerToken, viewerCsrf);
        assertThat(policy.decide(AdminOperation.VIEW, null)).isEqualTo(Decision.ALLOW);
        assertThat(policy.decide(AdminOperation.UPDATE, null)).isEqualTo(Decision.FORBIDDEN);
        assertThat(policy.decide(AdminOperation.DELETE, null)).isEqualTo(Decision.FORBIDDEN);
    }

    @Test
    void anotherSessionsCsrfTokenIsRejected() {
        request(adminToken, viewerCsrf);
        assertThat(policy.decide(AdminOperation.UPDATE, null)).isEqualTo(Decision.FORBIDDEN);
    }
}
