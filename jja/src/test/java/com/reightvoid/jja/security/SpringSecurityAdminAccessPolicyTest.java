package com.reightvoid.jja.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;

import com.reightvoid.jja.security.AdminAccessPolicy.Decision;

class SpringSecurityAdminAccessPolicyTest {

    private final SpringSecurityAdminAccessPolicy policy = new SpringSecurityAdminAccessPolicy("ADMIN");

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void noAuthenticationIsUnauthenticated() {
        assertThat(policy.decide(AdminOperation.VIEW, null)).isEqualTo(Decision.UNAUTHENTICATED);
    }

    @Test
    void anonymousIsUnauthenticated() {
        SecurityContextHolder.getContext().setAuthentication(new AnonymousAuthenticationToken(
                "key", "anonymousUser", AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")));
        assertThat(policy.decide(AdminOperation.VIEW, null)).isEqualTo(Decision.UNAUTHENTICATED);
    }

    @Test
    void wrongRoleIsForbidden() {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("bob", "x", "ROLE_USER"));
        assertThat(policy.decide(AdminOperation.DELETE, null)).isEqualTo(Decision.FORBIDDEN);
    }

    @Test
    void requiredRoleIsAllowed() {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("alice", "x", "ROLE_ADMIN"));
        assertThat(policy.decide(AdminOperation.UPDATE, null)).isEqualTo(Decision.ALLOW);
        assertThat(policy.currentUser()).isEqualTo("alice");
    }

    @Test
    void blankRoleAcceptsAnyAuthenticatedUser() {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("bob", "x", "ROLE_USER"));
        assertThat(new SpringSecurityAdminAccessPolicy("").decide(AdminOperation.VIEW, null)).isEqualTo(Decision.ALLOW);
    }
}
