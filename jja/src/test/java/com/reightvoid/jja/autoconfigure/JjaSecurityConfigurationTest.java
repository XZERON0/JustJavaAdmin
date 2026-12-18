package com.reightvoid.jja.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.reightvoid.jja.config.JjaProperties;
import com.reightvoid.jja.security.AdminAccessPolicy;
import com.reightvoid.jja.security.OpenAdminAccessPolicy;
import com.reightvoid.jja.security.SpringSecurityAdminAccessPolicy;
import com.reightvoid.jja.security.local.LocalAdminAccessPolicy;
import com.reightvoid.jja.security.local.LocalAdminService;

/** Which AdminAccessPolicy is chosen for which jja.security.mode. */
@ExtendWith(OutputCaptureExtension.class)
class JjaSecurityConfigurationTest {

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(JjaProperties.class)
    static class Props { }

    @Configuration(proxyBeanMethods = false)
    static class CustomPolicy {
        @Bean
        AdminAccessPolicy customPolicy() {
            return (operation, model) -> AdminAccessPolicy.Decision.FORBIDDEN;
        }
    }

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(Props.class);

    /** The custom configuration is listed first, as an application's own beans always come first. */
    private ApplicationContextRunner withJja(ApplicationContextRunner base) {
        return base.withUserConfiguration(JjaSecurityConfiguration.class);
    }

    /** JJA must not register filter chains, authentication managers, encoders etc. */
    private static void assertNoSpringSecurityBeans(org.springframework.context.ApplicationContext ctx) {
        for (String name : ctx.getBeanDefinitionNames()) {
            Class<?> type = ctx.getType(name);
            assertThat(type == null || !type.getName().startsWith("org.springframework.security."))
                    .as("bean %s of type %s", name, type).isTrue();
        }
    }

    @Test
    void defaultModeIsExternalSpringSecurity() {
        withJja(runner).run(ctx -> assertThat(ctx.getBean(AdminAccessPolicy.class))
                .isInstanceOf(SpringSecurityAdminAccessPolicy.class));
    }

    @Test
    void explicitExternalUsesSpringSecurity() {
        withJja(runner).withPropertyValues("jja.security.mode=EXTERNAL")
                .run(ctx -> assertThat(ctx.getBean(AdminAccessPolicy.class)).isInstanceOf(SpringSecurityAdminAccessPolicy.class));
    }

    @Test
    void externalWithoutSpringSecurityFailsInsteadOfOpeningTheAdmin() {
        withJja(runner).withClassLoader(new FilteredClassLoader(SecurityContextHolder.class))
                .run(ctx -> assertThat(ctx).hasFailed());
    }

    @Test
    void localModeUsesLocalPolicyAndRegistersNothingGlobal(@TempDir Path dir) {
        withJja(runner).withPropertyValues(
                "jja.security.mode=local",
                "jja.security.local.storage-path=" + dir.resolve("admins.tsv"),
                "jja.security.local.bcrypt-strength=4",
                "jja.security.local.initial-admin.password=correct-horse-1")
                .run(ctx -> {
                    assertThat(ctx).hasNotFailed();
                    assertThat(ctx.getBean(AdminAccessPolicy.class)).isInstanceOf(LocalAdminAccessPolicy.class);
                    assertThat(ctx.getBean(LocalAdminService.class).hasAny()).isTrue();
                    // nothing that could collide with the host application
                    assertThat(ctx).doesNotHaveBean(PasswordEncoder.class);
                    assertThat(ctx).doesNotHaveBean(UserDetailsService.class);
                    assertNoSpringSecurityBeans(ctx);
                });
    }

    @Test
    void disabledModeIsOpenAndWarns(CapturedOutput output) {
        withJja(runner).withPropertyValues("jja.security.mode=disabled").run(ctx -> {
            assertThat(ctx.getBean(AdminAccessPolicy.class)).isInstanceOf(OpenAdminAccessPolicy.class);
            assertNoSpringSecurityBeans(ctx);
        });
        assertThat(output).contains("DISABLED").contains("NO authorization");
    }

    @Test
    void customPolicyWinsInEveryMode(@TempDir Path dir) {
        for (String mode : new String[] { "external", "local", "disabled" }) {
            runner.withUserConfiguration(CustomPolicy.class, JjaSecurityConfiguration.class)
                    .withPropertyValues(
                            "jja.security.mode=" + mode,
                            "jja.security.local.storage-path=" + dir.resolve(mode + ".tsv"),
                            "jja.security.local.bcrypt-strength=4",
                            "jja.security.local.initial-admin.password=correct-horse-1")
                    .run(ctx -> {
                        assertThat(ctx).hasSingleBean(AdminAccessPolicy.class);
                        assertThat(ctx.getBean(AdminAccessPolicy.class))
                                .isSameAs(ctx.getBean("customPolicy"));
                    });
        }
    }

    @Test
    void unknownModeFailsTheStartup() {
        withJja(runner).withPropertyValues("jja.security.mode=banana")
                .run(ctx -> assertThat(ctx).hasFailed());
    }

    @Test
    void blankModeFailsTheStartup() {
        withJja(runner).withPropertyValues("jja.security.mode=")
                .run(ctx -> assertThat(ctx).hasFailed());
    }
}
