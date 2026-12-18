package com.reightvoid.jja.autoconfigure;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.AutoConfigurationPackages;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.context.EnvironmentAware;
import org.springframework.context.annotation.ImportBeanDefinitionRegistrar;
import org.springframework.core.env.Environment;
import org.springframework.core.type.AnnotationMetadata;
import org.springframework.beans.factory.support.BeanDefinitionRegistry;

/**
 * jja.standalone.packages-to-scan: extra packages whose @Entity classes JJA's persistence
 * unit should include. This is how the Standalone application picks up the entities of
 * another project (shared entity jar on the class path) without any @EntityScan of its own.
 *
 * Embedded applications normally do not need it; if they use @EntityScan, that annotation
 * takes precedence over these packages.
 */
class JjaEntityPackagesRegistrar implements ImportBeanDefinitionRegistrar, EnvironmentAware {

    private static final Logger log = LoggerFactory.getLogger(JjaEntityPackagesRegistrar.class);

    private Environment environment;

    @Override
    public void setEnvironment(Environment environment) {
        this.environment = environment;
    }

    @Override
    public void registerBeanDefinitions(AnnotationMetadata metadata, BeanDefinitionRegistry registry) {
        List<String> packages = Binder.get(environment)
                .bind("jja.standalone.packages-to-scan", Bindable.listOf(String.class))
                .orElse(List.of());
        if (packages.isEmpty()) {
            return;
        }
        AutoConfigurationPackages.register(registry, packages.toArray(String[]::new));
        log.info("JJA: scanning for entities in {}", packages);
    }
}
