package com.reightvoid.jja.security;

import com.reightvoid.jja.core.AdminModelDefinition;

/** Fallback when Spring Security is not on the classpath: everything is allowed. */
public class OpenAdminAccessPolicy implements AdminAccessPolicy {

    @Override
    public Decision decide(AdminOperation operation, AdminModelDefinition model) {
        return Decision.ALLOW;
    }
}
