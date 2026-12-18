package com.reightvoid.jja.security;

import com.reightvoid.jja.core.AdminModelDefinition;

/**
 * Used by jja.security.mode=DISABLED: JJA itself lets every request through.
 * It does not touch the host application's Spring Security - if the application
 * protects the admin path, those rules still apply before a request reaches JJA.
 */
public class OpenAdminAccessPolicy implements AdminAccessPolicy {

    @Override
    public Decision decide(AdminOperation operation, AdminModelDefinition model) {
        return Decision.ALLOW;
    }
}
