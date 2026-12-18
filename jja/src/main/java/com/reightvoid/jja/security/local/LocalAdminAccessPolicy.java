package com.reightvoid.jja.security.local;

import java.util.Optional;

import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.reightvoid.jja.core.AdminModelDefinition;
import com.reightvoid.jja.security.AdminAccessPolicy;
import com.reightvoid.jja.security.AdminOperation;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Access control of LOCAL mode: a valid JJA session is required; VIEWERs can only read;
 * every state-changing operation must also carry the session's CSRF token.
 */
public class LocalAdminAccessPolicy implements AdminAccessPolicy {

    private static final String REQUEST_ATTRIBUTE = LocalAdminAccessPolicy.class.getName() + ".SESSION";

    private final LocalAuthenticationService authentication;
    private final LocalSessionCookies cookies;

    public LocalAdminAccessPolicy(LocalAuthenticationService authentication, LocalSessionCookies cookies) {
        this.authentication = authentication;
        this.cookies = cookies;
    }

    @Override
    public Decision decide(AdminOperation operation, AdminModelDefinition model) {
        HttpServletRequest request = currentRequest();
        Optional<LocalAuthenticationService.SessionView> session = session(request);
        if (session.isEmpty()) {
            return Decision.UNAUTHENTICATED;
        }
        if (operation != AdminOperation.VIEW) {
            if (!LocalSessionCookies.csrfMatches(request, session.get().csrfToken())) {
                return Decision.FORBIDDEN;
            }
            if (session.get().role() != LocalAdmin.Role.ADMIN) {
                return Decision.FORBIDDEN;
            }
        }
        return Decision.ALLOW;
    }

    @Override
    public String currentUser() {
        return session(currentRequest()).map(LocalAuthenticationService.SessionView::username).orElse(null);
    }

    /** Session of the current request, resolved at most once per request. */
    Optional<LocalAuthenticationService.SessionView> session(HttpServletRequest request) {
        if (request == null) {
            return Optional.empty();
        }
        Object cached = request.getAttribute(REQUEST_ATTRIBUTE);
        if (cached instanceof LocalAuthenticationService.SessionView view) {
            return Optional.of(view);
        }
        Optional<LocalAuthenticationService.SessionView> resolved =
                authentication.resolve(cookies.read(request));
        resolved.ifPresent(v -> request.setAttribute(REQUEST_ATTRIBUTE, v));
        return resolved;
    }

    private static HttpServletRequest currentRequest() {
        RequestAttributes attrs = RequestContextHolder.getRequestAttributes();
        return attrs instanceof ServletRequestAttributes sra ? sra.getRequest() : null;
    }
}
