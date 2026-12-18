package com.reightvoid.jja.autoconfigure;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.PlatformTransactionManager;

import com.reightvoid.jja.api.JjaAdmin;
import com.reightvoid.jja.config.JjaProperties;
import com.reightvoid.jja.controller.AdminAuthController;
import com.reightvoid.jja.controller.AdminController;
import com.reightvoid.jja.core.AdminModelService;
import com.reightvoid.jja.core.AdminRegistry;
import com.reightvoid.jja.data.EntityDataService;
import com.reightvoid.jja.data.EntityMutationService;
import com.reightvoid.jja.data.EntityQueryService;
import com.reightvoid.jja.data.LabelResolver;
import com.reightvoid.jja.data.RecordMapper;
import com.reightvoid.jja.discovery.JpaEntityDiscovery;
import com.reightvoid.jja.exception.AdminExceptionHandler;
import com.reightvoid.jja.metadata.EntityMetadataService;
import com.reightvoid.jja.scanner.AdminModelScanner;
import com.reightvoid.jja.security.AdminAccessPolicy;
import com.reightvoid.jja.security.local.LocalAdminBootstrap;
import com.reightvoid.jja.security.local.LocalAuthenticationService;
import com.reightvoid.jja.security.local.LocalSessionCookies;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;

@AutoConfiguration(afterName = {
        "org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration",
        "org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration",
        "org.springframework.boot.jpa.autoconfigure.JpaBaseConfiguration",
        "org.springframework.boot.transaction.autoconfigure.TransactionAutoConfiguration",
        "org.springframework.boot.autoconfigure.transaction.TransactionAutoConfiguration"
})
@ConditionalOnProperty(prefix = "jja", name = "enabled", havingValue = "true", matchIfMissing = true)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnBean(EntityManagerFactory.class)
@EnableConfigurationProperties(JjaProperties.class)
@Import({ JjaSecurityConfiguration.class, JjaEntityPackagesRegistrar.class })
public class JjaAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public AdminRegistry adminRegistry() {
        return new AdminRegistry();
    }

    @Bean
    @ConditionalOnMissingBean
    public JjaAdmin jjaAdmin() {
        return JjaAdmin.create();
    }

    @Bean
    @ConditionalOnMissingBean
    public EntityMetadataService entityMetadataService(EntityManagerFactory emf) {
        return new EntityMetadataService(emf);
    }

    @Bean
    @ConditionalOnMissingBean
    public AdminModelService adminModelService(
            AdminRegistry registry,
            EntityMetadataService metadata,
            EntityManagerFactory emf,
            JjaProperties properties) {
        return new AdminModelService(registry, metadata, emf, properties);
    }

    @Bean
    @ConditionalOnMissingBean
    public AdminModelScanner adminModelScanner(ApplicationContext context) {
        return new AdminModelScanner(context);
    }

    @Bean
    @ConditionalOnMissingBean
    public JpaEntityDiscovery jpaEntityDiscovery(
            EntityManagerFactory emf,
            AdminRegistry registry,
            JjaAdmin admin,
            AdminModelScanner scanner,
            AdminModelService modelService) {
        return new JpaEntityDiscovery(emf, registry, admin, scanner, modelService);
    }

    // ---- data layer ----

    @Bean
    @ConditionalOnMissingBean
    public LabelResolver jjaLabelResolver(EntityManagerFactory emf) {
        return new LabelResolver(emf);
    }

    @Bean
    @ConditionalOnMissingBean
    public RecordMapper jjaRecordMapper(EntityManagerFactory emf, LabelResolver labels) {
        return new RecordMapper(emf, labels);
    }

    @Bean
    @ConditionalOnMissingBean
    public EntityQueryService entityQueryService(EntityManager em, LabelResolver labels) {
        return new EntityQueryService(em, labels);
    }

    @Bean
    @ConditionalOnMissingBean
    public EntityMutationService entityMutationService(EntityManager em, EntityQueryService queries) {
        return new EntityMutationService(em, queries);
    }

    @Bean
    @ConditionalOnMissingBean
    public EntityDataService entityDataService(
            EntityQueryService queries,
            EntityMutationService mutations,
            RecordMapper mapper,
            PlatformTransactionManager txManager) {
        return new EntityDataService(queries, mutations, mapper, txManager);
    }

    // ---- web ----

    @Bean
    @ConditionalOnMissingBean
    public AdminController adminController(
            AdminModelService models,
            EntityDataService data,
            AdminAccessPolicy policy,
            JjaProperties properties) {
        return new AdminController(models, data, policy, properties);
    }

    @Bean
    @ConditionalOnMissingBean
    public AdminAuthController adminAuthController(
            JjaProperties properties,
            AdminAccessPolicy policy,
            ObjectProvider<LocalAuthenticationService> local,
            ObjectProvider<LocalSessionCookies> cookies,
            ObjectProvider<LocalAdminBootstrap> bootstrap) {
        return new AdminAuthController(properties, policy,
                local.getIfAvailable(), cookies.getIfAvailable(), bootstrap.getIfAvailable());
    }

    @Bean
    @ConditionalOnMissingBean
    public AdminExceptionHandler adminExceptionHandler() {
        return new AdminExceptionHandler();
    }
}
