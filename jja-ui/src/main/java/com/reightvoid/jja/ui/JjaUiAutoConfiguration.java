package com.reightvoid.jja.ui;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import com.reightvoid.jja.autoconfigure.JjaAutoConfiguration;
import com.reightvoid.jja.config.JjaProperties;

/**
 * Serves the bundled Vue admin at {jja.base-path}/ (default /admin/).
 * Remove the jja-ui dependency to run the API only.
 */
@AutoConfiguration(after = JjaAutoConfiguration.class)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnProperty(prefix = "jja", name = {"enabled", "ui.enabled"}, havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(JjaProperties.class)
public class JjaUiAutoConfiguration {

    @Bean
    public WebMvcConfigurer jjaUiWebMvcConfigurer(JjaProperties properties) {
        String base = properties.getBasePath();

        return new WebMvcConfigurer() {

            @Override
            public void addResourceHandlers(ResourceHandlerRegistry registry) {
                registry.addResourceHandler(base + "/**")
                        .addResourceLocations("classpath:/META-INF/jja-admin/");
            }

            @Override
            public void addViewControllers(ViewControllerRegistry registry) {
                registry.addRedirectViewController(base, base + "/");
                registry.addViewController(base + "/").setViewName("forward:" + base + "/index.html");
            }
        };
    }
}
