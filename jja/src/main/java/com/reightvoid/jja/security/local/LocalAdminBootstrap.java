package com.reightvoid.jja.security.local;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.SecureRandom;
import java.util.Base64;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;

import com.reightvoid.jja.config.JjaProperties;

/**
 * Creates the first administrator when the store is empty.
 *
 * With jja.security.local.initial-admin.password the given password is used (and is
 * not logged). Without it a random password is generated and written to
 * "initial-admin-password.txt" (owner-only) next to the store; the log only names the
 * file. Change the password after the first login, the file is then deleted.
 */
public class LocalAdminBootstrap implements InitializingBean {

    static final String PASSWORD_FILE = "initial-admin-password.txt";

    private static final Logger log = LoggerFactory.getLogger(LocalAdminBootstrap.class);

    private final LocalAdminService service;
    private final JjaProperties.Security.InitialAdmin initial;
    private final Path storeDir;

    public LocalAdminBootstrap(LocalAdminService service, JjaProperties.Security.InitialAdmin initial, Path storeFile) {
        this.service = service;
        this.initial = initial;
        Path parent = storeFile.toAbsolutePath().getParent();
        this.storeDir = parent == null ? Path.of(".").toAbsolutePath() : parent;
    }

    @Override
    public void afterPropertiesSet() {
        if (service.hasAny()) {
            return;
        }
        String username = initial.getUsername() == null || initial.getUsername().isBlank()
                ? "admin" : initial.getUsername().trim();
        String password = initial.getPassword();
        if (password != null && !password.isEmpty()) {
            service.create(username, password, LocalAdmin.Role.ADMIN);
            log.info("JJA: created the initial local administrator '{}' from configuration.", username);
            return;
        }
        String generated = randomPassword();
        service.create(username, generated, LocalAdmin.Role.ADMIN);
        Path out = storeDir.resolve(PASSWORD_FILE);
        writeOwnerOnly(out, "username: " + username + System.lineSeparator() + "password: " + generated
                + System.lineSeparator());
        log.warn("JJA: created the initial local administrator '{}'. Its generated password is in {} "
                + "(readable only by the owner). Sign in, change the password and the file is removed.",
                username, out);
    }

    /** Removes the generated-password file once a real password has been chosen. */
    public void forgetGeneratedPassword() {
        try {
            Files.deleteIfExists(storeDir.resolve(PASSWORD_FILE));
        } catch (IOException e) {
            log.warn("JJA: could not delete {}", storeDir.resolve(PASSWORD_FILE));
        }
    }

    private static String randomPassword() {
        byte[] b = new byte[18];
        new SecureRandom().nextBytes(b);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b); // 24 chars
    }

    private static void writeOwnerOnly(Path file, String content) {
        try {
            Files.createDirectories(file.getParent());
            Files.deleteIfExists(file);
            try {
                Files.createFile(file, java.nio.file.attribute.PosixFilePermissions
                        .asFileAttribute(PosixFilePermissions.fromString("rw-------")));
            } catch (UnsupportedOperationException e) {
                Files.createFile(file); // non-POSIX file system
            }
            Files.writeString(file, content, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("JJA: cannot write " + file, e);
        }
    }
}
