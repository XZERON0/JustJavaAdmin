package com.reightvoid.jja.autoconfigure;

import java.nio.file.Path;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import com.reightvoid.jja.config.JjaProperties;
import com.reightvoid.jja.security.AdminAccessPolicy;
import com.reightvoid.jja.security.OpenAdminAccessPolicy;
import com.reightvoid.jja.security.SpringSecurityAdminAccessPolicy;
import com.reightvoid.jja.security.local.FileLocalAdminRepository;
import com.reightvoid.jja.security.local.LocalAdminAccessPolicy;
import com.reightvoid.jja.security.local.LocalAdminBootstrap;
import com.reightvoid.jja.security.local.LocalAdminRepository;
import com.reightvoid.jja.security.local.LocalAdminService;
import com.reightvoid.jja.security.local.LocalAuthenticationService;
import com.reightvoid.jja.security.local.LocalSessionCookies;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.core.env.Environment;
/**
 * Picks the AdminAccessPolicy for jja.security.mode. This class is only about
 * JJA's own
 * authorization: it never registers a SecurityFilterChain, UserDetailsService,
 * AuthenticationManager, PasswordEncoder or anything else the host application
 * could
 * collide with.
 *
 * Every policy is @ConditionalOnMissingBean(AdminAccessPolicy.class), so a bean
 * defined by
 * the application always wins in every mode (no @Primary involved).
 */
@Configuration(proxyBeanMethods = false)
public class JjaSecurityConfiguration {

    private static final String SPRING_SECURITY = "org.springframework.security.core.context.SecurityContextHolder";

    /**
     * Validates explicitly configured security mode.
     *
     * Spring Boot's ConfigurationProperties binder may treat an empty value
     * as absent and preserve the default enum value. We must distinguish
     * an omitted property from an explicitly blank one.
     */
    @Bean
    InitializingBean validateSecurityMode(Environment environment) {
        return () -> {
            String mode = environment.getProperty("jja.security.mode");

            if (mode != null && mode.isBlank()) {
                throw new IllegalStateException(
                        "JJA: jja.security.mode must not be blank. "
                                + "Use EXTERNAL, LOCAL or DISABLED.");
            }
        };
    }

    // ---- EXTERNAL (default) ----
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnProperty(prefix = "jja.security", name = "mode", havingValue = "external", matchIfMissing = true)
    static class ExternalMode {

        @Configuration(proxyBeanMethods = false)
        @ConditionalOnClass(name = SPRING_SECURITY)
        static class WithSpringSecurity {

            @Bean
            @ConditionalOnMissingBean(AdminAccessPolicy.class)
            AdminAccessPolicy springSecurityAdminAccessPolicy(JjaProperties properties) {
                return new SpringSecurityAdminAccessPolicy(properties.getSecurity().getRequiredRole());
            }
        }

        /** EXTERNAL without Spring Security must never silently become "open". */
        @Configuration(proxyBeanMethods = false)
        @ConditionalOnMissingClass(SPRING_SECURITY)
        static class WithoutSpringSecurity {

            @Bean
            @ConditionalOnMissingBean(AdminAccessPolicy.class)
            AdminAccessPolicy missingSpringSecurity() {
                throw new IllegalStateException(
                        "JJA: jja.security.mode=EXTERNAL needs Spring Security on the classpath "
                                + "(spring-boot-starter-security), or define your own AdminAccessPolicy bean, "
                                + "or choose jja.security.mode=LOCAL / DISABLED explicitly.");
            }
        }
    }

    // ---- LOCAL ----

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnProperty(prefix = "jja.security", name = "mode", havingValue = "local")
    static class LocalMode {

        @Bean
        @ConditionalOnMissingBean(LocalAdminRepository.class)
        LocalAdminRepository jjaLocalAdminRepository(JjaProperties properties) {
            return new FileLocalAdminRepository(storeFile(properties));
        }

        @Bean
        @ConditionalOnMissingBean
        LocalAdminService jjaLocalAdminService(LocalAdminRepository repository, JjaProperties properties) {
            // the encoder is private to JJA - deliberately not a bean
            return new LocalAdminService(repository,
                    new BCryptPasswordEncoder(properties.getSecurity().getLocal().getBcryptStrength()));
        }

        @Bean
        @ConditionalOnMissingBean
        LocalAuthenticationService jjaLocalAuthenticationService(LocalAdminService admins, JjaProperties properties) {
            JjaProperties.Security.Local l = properties.getSecurity().getLocal();
            return new LocalAuthenticationService(admins, new LocalAuthenticationService.Settings(
                    l.getSessionTimeout(), l.getSessionMaxAge(), l.getMaxFailedAttempts(), l.getLockDuration()));
        }

        @Bean
        @ConditionalOnMissingBean
        LocalSessionCookies jjaLocalSessionCookies(JjaProperties properties) {
            JjaProperties.Security.Local l = properties.getSecurity().getLocal();
            return new LocalSessionCookies(l.getCookieName(), properties.getBasePath(), l.getCookieSecure());
        }

        @Bean
        @ConditionalOnMissingBean
        LocalAdminBootstrap jjaLocalAdminBootstrap(LocalAdminService admins, JjaProperties properties) {
            return new LocalAdminBootstrap(admins, properties.getSecurity().getLocal().getInitialAdmin(),
                    storeFile(properties));
        }

        @Bean
        @ConditionalOnMissingBean(AdminAccessPolicy.class)
        AdminAccessPolicy localAdminAccessPolicy(LocalAuthenticationService authentication,
                LocalSessionCookies cookies) {
            return new LocalAdminAccessPolicy(authentication, cookies);
        }

        private static Path storeFile(JjaProperties properties) {
            String configured = properties.getSecurity().getLocal().getStoragePath();
            if (configured != null && !configured.isBlank()) {
                return Path.of(configured);
            }
            return Path.of(System.getProperty("user.home"), ".jja", "local-admins.tsv");
        }
    }

    // ---- DISABLED ----

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnProperty(prefix = "jja.security", name = "mode", havingValue = "disabled")
    static class DisabledMode {

        private static final Logger log = LoggerFactory.getLogger(DisabledMode.class);

        @Bean
        @ConditionalOnMissingBean(AdminAccessPolicy.class)
        AdminAccessPolicy openAdminAccessPolicy(JjaProperties properties) {
            log.warn("JJA: jja.security.mode=DISABLED - the admin API at {}/api performs NO authorization. "
                    + "Use this for development and tests only. Access rules of the host application's "
                    + "Spring Security (if any) still apply.", properties.getBasePath());
            return new OpenAdminAccessPolicy();
        }
    }
}
