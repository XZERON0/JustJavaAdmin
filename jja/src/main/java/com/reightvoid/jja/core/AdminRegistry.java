package com.reightvoid.jja.core;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import com.reightvoid.jja.exception.AdminNotFoundException;

public class AdminRegistry {

    private final Map<String, AdminModelDefinition> models = new LinkedHashMap<>();

    public synchronized void register(AdminModelDefinition definition) {
        Objects.requireNonNull(definition, "Definition must not be null");

        if (definition.entityClass() == null || definition.config() == null) {
            throw new IllegalArgumentException("Entity class and config must not be null");
        }
        String path = definition.path();
        String name = definition.name();
        if (path == null || !path.matches("[a-z][a-z0-9-]*")) {
            throw new IllegalArgumentException("Invalid admin model path: " + path);
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Invalid admin model name");
        }
        boolean alreadyRegistered = models.values().stream()
                .anyMatch(model -> model.entityClass().equals(definition.entityClass()));

        if (alreadyRegistered) {
            throw new IllegalArgumentException("Entity already registered: " + definition.entityClass());
        }
        if (models.containsKey(path)) {
            throw new IllegalArgumentException("Model path already registered: " + path);
        }

        models.put(path, definition);
    }

    public synchronized AdminModelDefinition get(String path) {
        AdminModelDefinition definition = models.get(path);
        if (definition == null) {
            throw new AdminNotFoundException("Unknown admin model: " + path);
        }
        return definition;
    }

    public synchronized AdminModelDefinition findByEntityClassName(String className) {
        return models.values().stream()
                .filter(m -> m.entityClass().getName().equals(className))
                .findFirst()
                .orElse(null);
    }

    public synchronized Collection<AdminModelDefinition> getAll() {
        return List.copyOf(models.values());
    }
}
