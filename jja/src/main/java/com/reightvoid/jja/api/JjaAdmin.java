package com.reightvoid.jja.api;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

public class JjaAdmin {

    private final Map<Class<?>, AdminModelConfig> models =
            new LinkedHashMap<>();

    private final Set<Class<?>> excludedModels =
            new LinkedHashSet<>();

    public static JjaAdmin create() {
        return new JjaAdmin();
    }

    public JjaAdmin register(Class<?> entityClass) {
        return register(entityClass, config -> {});
    }

    public JjaAdmin register(
            Class<?> entityClass,
            Consumer<AdminModelConfig> customizer
    ) {
        if (entityClass == null || customizer == null) {
            throw new IllegalArgumentException(
                    "Entity class and customizer must not be null"
            );
        }

        AdminModelConfig config = new AdminModelConfig();

        config.name(entityClass.getSimpleName());
        config.path(toPath(entityClass.getSimpleName()));

        customizer.accept(config);

        models.put(entityClass, config.copy());
        excludedModels.remove(entityClass);

        return this;
    }

    public JjaAdmin exclude(Class<?> entityClass) {
        models.remove(entityClass);
        excludedModels.add(entityClass);
        return this;
    }

    public AdminModelConfig getConfig(Class<?> entityClass) {
        AdminModelConfig config = models.get(entityClass);
        return config == null ? null : config.copy();
    }

    public boolean isExcluded(Class<?> entityClass) {
        return excludedModels.contains(entityClass);
    }

    private String toPath(String name) {
        return name
                .replaceAll("([a-z0-9])([A-Z])", "$1-$2")
                .toLowerCase();
    }
}