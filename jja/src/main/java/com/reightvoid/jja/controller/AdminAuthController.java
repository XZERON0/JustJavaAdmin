package com.reightvoid.jja.controller;

import java.util.Locale;
import java.util.Optional;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.reightvoid.jja.config.JjaProperties;
import com.reightvoid.jja.dto.AuthStatus;
import com.reightvoid.jja.dto.ChangePasswordRequest;
import com.reightvoid.jja.dto.LoginRequest;
import com.reightvoid.jja.exception.AdminAccessDeniedException;
import com.reightvoid.jja.exception.AdminBadRequestException;
import com.reightvoid.jja.exception.AdminNotFoundException;
import com.reightvoid.jja.security.AdminAccessPolicy;
import com.reightvoid.jja.security.AdminOperation;
import com.reightvoid.jja.security.local.LocalAdminBootstrap;
import com.reightvoid.jja.security.local.LocalAuthenticationService;
import com.reightvoid.jja.security.local.LocalSessionCookies;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Authentication endpoints of the admin: {base-path}/api/auth/...
 *
 * GET /status works in every mode and needs no login, so the UI can tell which sign-in
 * flow applies. login / logout / change-password exist only in LOCAL mode (404 otherwise).
 */
@RestController
@RequestMapping("${jja.base-path:/admin}/api/auth")
public class AdminAuthController {

    private final JjaProperties properties;
    private final AdminAccessPolicy policy;
    private final LocalAuthenticationService local;     // null unless LOCAL
    private final LocalSessionCookies cookies;          // null unless LOCAL
    private final LocalAdminBootstrap bootstrap;        // may be null

    public AdminAuthController(
            JjaProperties properties,
            AdminAccessPolicy policy,
            LocalAuthenticationService local,
            LocalSessionCookies cookies,
            LocalAdminBootstrap bootstrap) {
        this.properties = properties;
        this.policy = policy;
        this.local = local;
        this.cookies = cookies;
        this.bootstrap = bootstrap;
    }

    @GetMapping("/status")
    public AuthStatus status(HttpServletRequest request, HttpServletResponse response) {
        noStore(response);
        String mode = properties.getSecurity().getMode().name().toLowerCase(Locale.ROOT);
        if (isLocal()) {
            return localStatus(mode, local.resolve(cookies.read(request)));
        }
        boolean ok = policy.decide(AdminOperation.VIEW, null) == AdminAccessPolicy.Decision.ALLOW;
        return new AuthStatus(mode, false, ok, ok ? policy.currentUser() : null, null, null);
    }

    @PostMapping(value = "/login", consumes = MediaType.APPLICATION_JSON_VALUE)
    public AuthStatus login(
            @RequestBody LoginRequest body, HttpServletRequest request, HttpServletResponse response) {
        requireLocal();
        noStore(response);
        if (body == null || body.username() == null || body.username().isBlank()
                || body.password() == null || body.password().isEmpty()) {
            throw new AdminBadRequestException("Username and password are required");
        }
        local.logout(cookies.read(request)); // never reuse an old session id
        LocalAuthenticationService.LoginResult result =
                local.login(body.username(), body.password(), request.getRemoteAddr());
        cookies.write(request, response, result.token());
        return localStatus("local", Optional.of(result.session()));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(HttpServletRequest request, HttpServletResponse response) {
        requireLocal();
        noStore(response);
        String token = cookies.read(request);
        Optional<LocalAuthenticationService.SessionView> session = local.resolve(token);
        if (session.isPresent() && !LocalSessionCookies.csrfMatches(request, session.get().csrfToken())) {
            throw new AdminAccessDeniedException("Invalid CSRF token", false);
        }
        local.logout(token);
        cookies.clear(request, response);
        return ResponseEntity.noContent().build();
    }

    @PostMapping(value = "/change-password", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Void> changePassword(
            @RequestBody ChangePasswordRequest body, HttpServletRequest request, HttpServletResponse response) {
        requireLocal();
        noStore(response);
        LocalAuthenticationService.SessionView session = local.resolve(cookies.read(request))
                .orElseThrow(() -> new AdminAccessDeniedException("Authentication required", true));
        if (!LocalSessionCookies.csrfMatches(request, session.csrfToken())) {
            throw new AdminAccessDeniedException("Invalid CSRF token", false);
        }
        if (body == null) {
            throw new AdminBadRequestException("Request body is required");
        }
        local.admins().changePassword(session.username(), body.currentPassword(), body.newPassword());
        local.invalidateAll(session.username());   // every session must sign in again
        if (bootstrap != null) {
            bootstrap.forgetGeneratedPassword();
        }
        cookies.clear(request, response);
        return ResponseEntity.noContent().build();
    }

    // ---- helpers ----

    private boolean isLocal() {
        return properties.getSecurity().getMode() == JjaProperties.Mode.LOCAL && local != null && cookies != null;
    }

    private void requireLocal() {
        if (!isLocal()) {
            throw new AdminNotFoundException("Local authentication is not enabled");
        }
    }

    private static AuthStatus localStatus(String mode, Optional<LocalAuthenticationService.SessionView> session) {
        return new AuthStatus(mode, true, session.isPresent(),
                session.map(LocalAuthenticationService.SessionView::username).orElse(null),
                session.map(s -> s.role().name()).orElse(null),
                session.map(LocalAuthenticationService.SessionView::csrfToken).orElse(null));
    }

    private static void noStore(HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
    }
}
