package com.reightvoid.jja.discovery;

import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;

import com.reightvoid.jja.api.AdminModelConfig;
import com.reightvoid.jja.api.JjaAdmin;
import com.reightvoid.jja.core.AdminModelDefinition;
import com.reightvoid.jja.core.AdminModelService;
import com.reightvoid.jja.core.AdminRegistry;
import com.reightvoid.jja.scanner.AdminModelScanner;

import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.metamodel.EntityType;

/**
 * Registers every JPA entity in the admin.
 * Priority of settings: JjaAdmin Java API > @AdminModel > auto defaults.
 */
public class JpaEntityDiscovery implements SmartInitializingSingleton {

    private static final Logger log = LoggerFactory.getLogger(JpaEntityDiscovery.class);

    private final EntityManagerFactory emf;
    private final AdminRegistry registry;
    private final JjaAdmin admin;
    private final AdminModelScanner scanner;
    private final AdminModelService modelService;

    public JpaEntityDiscovery(
            EntityManagerFactory emf,
            AdminRegistry registry,
            JjaAdmin admin,
            AdminModelScanner scanner,
            AdminModelService modelService) {
        this.emf = emf;
        this.registry = registry;
        this.admin = admin;
        this.scanner = scanner;
        this.modelService = modelService;
    }

    @Override
    public void afterSingletonsInstantiated() {
        Map<Class<?>, AdminModelConfig> annotated = scanner.scan();

        for (EntityType<?> entity : emf.getMetamodel().getEntities()) {
            Class<?> entityClass = entity.getJavaType();

            if (entityClass == null || admin.isExcluded(entityClass)) {
                continue;
            }
            if (!entity.hasSingleIdAttribute()) {
                log.warn("JJA: skipping {} - composite ids are not supported yet", entityClass.getName());
                continue;
            }

            AdminModelConfig config = admin.getConfig(entityClass);
            if (config == null) {
                config = annotated.get(entityClass);
            }
            if (config == null) {
                config = new AdminModelConfig();
            }
            config = config.copy();

            String simple = entityClass.getSimpleName();
            if (config.getName() == null || config.getName().isBlank()) {
                config.name(simple);
            }
            if (config.getPath() == null || config.getPath().isBlank()) {
                config.path(toPath(simple));
            }

            registry.register(new AdminModelDefinition(entityClass, config));
            log.info("JJA: registered {} -> /{}", entityClass.getName(), config.getPath());
        }

        modelService.validateAll();
    }

    private String toPath(String name) {
        return name.replaceAll("([a-z0-9])([A-Z])", "$1-$2").toLowerCase();
    }
}
