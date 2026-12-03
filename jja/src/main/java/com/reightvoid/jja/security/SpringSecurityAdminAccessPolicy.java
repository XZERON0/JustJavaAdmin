package com.reightvoid.jja.security;

import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import com.reightvoid.jja.core.AdminModelDefinition;

/**
 * Uses the host application's Spring Security context: the user must be
 * authenticated and (if configured) hold the required role.
 */
public class SpringSecurityAdminAccessPolicy implements AdminAccessPolicy {

    private final String requiredRole;

    public SpringSecurityAdminAccessPolicy(String requiredRole) {
        this.requiredRole = requiredRole == null ? "" : requiredRole.trim();
    }

    @Override
    public Decision decide(AdminOperation operation, AdminModelDefinition model) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            return Decision.UNAUTHENTICATED;
        }
        if (requiredRole.isEmpty()) {
            return Decision.ALLOW;
        }
        String withPrefix = requiredRole.startsWith("ROLE_") ? requiredRole : "ROLE_" + requiredRole;
        for (GrantedAuthority a : auth.getAuthorities()) {
            String name = a.getAuthority();
            if (withPrefix.equals(name) || requiredRole.equals(name)) {
                return Decision.ALLOW;
            }
        }
        return Decision.FORBIDDEN;
    }

    @Override
    public String currentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth == null ? null : auth.getName();
    }
}
