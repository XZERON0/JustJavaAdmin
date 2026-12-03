package com.reightvoid.jja.security;

import com.reightvoid.jja.core.AdminModelDefinition;

/**
 * Decides who may do what in the admin. Define your own bean of this type
 * to get per-model / per-operation permissions; it replaces the default one.
 */
public interface AdminAccessPolicy {

    enum Decision { ALLOW, UNAUTHENTICATED, FORBIDDEN }

    /** model is null for requests that are not about a single model (index, info). */
    Decision decide(AdminOperation operation, AdminModelDefinition model);

    /** Name of the current user for the UI, or null. */
    default String currentUser() {
        return null;
    }
}
