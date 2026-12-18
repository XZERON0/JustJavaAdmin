package com.reightvoid.jja.security.local;

import java.util.List;
import java.util.Optional;

/** Storage of local administrators. Define your own bean to keep them somewhere else. */
public interface LocalAdminRepository {

    Optional<LocalAdmin> findByUsername(String username);

    List<LocalAdmin> findAll();

    /** Inserts or replaces by username. Must be durable when it returns. */
    void save(LocalAdmin admin);

    default long count() {
        return findAll().size();
    }
}
