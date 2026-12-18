package com.reightvoid.jja.standalone;

import java.util.Map;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;

/**
 * Runs JJA as its own Spring Boot application against another application's database.
 *
 * Deliberately NOT a @SpringBootApplication / @Configuration: a host application that
 * happens to component-scan this package must not pick it up by accident. It is only
 * ever started through {@link #main(String[])} (jar built with -Pstandalone).
 *
 * Defaults (all overridable with normal Spring Boot configuration):
 *  - jja.security.mode=local     own administrators, independent of the main application
 *  - spring.jpa.hibernate.ddl-auto=none   never alter the foreign schema
 *  - spring.jpa.open-in-view=false
 *
 * Required: spring.datasource.* (url, username, password), a JDBC driver and the entity
 * classes on the class path, and jja.standalone.packages-to-scan naming the entity packages.
 */
@EnableAutoConfiguration
public class JjaStandaloneApplication {

    public static void main(String[] args) {
        SpringApplication app = new SpringApplication(JjaStandaloneApplication.class);
        app.setDefaultProperties(Map.of(
                "jja.security.mode", "local",
                "spring.jpa.hibernate.ddl-auto", "none",
                "spring.jpa.open-in-view", "false",
                "spring.application.name", "jja-standalone"));
        app.run(args);
    }
}
