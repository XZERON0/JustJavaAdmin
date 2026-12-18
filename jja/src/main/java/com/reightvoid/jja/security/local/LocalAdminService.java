package com.reightvoid.jja.security.local;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

import org.springframework.security.crypto.password.PasswordEncoder;

import com.reightvoid.jja.exception.AdminBadRequestException;

/** Creates local administrators and changes their passwords. Never logs a password. */
public class LocalAdminService {

    public static final int MIN_PASSWORD_LENGTH = 10;
    /** BCrypt silently ignores bytes after 72, so longer passwords are rejected instead. */
    public static final int MAX_PASSWORD_BYTES = 72;

    private static final Pattern USERNAME = Pattern.compile("[A-Za-z0-9._@-]{3,64}");

    private final LocalAdminRepository repository;
    private final PasswordEncoder encoder;
    private final Clock clock;

    public LocalAdminService(LocalAdminRepository repository, PasswordEncoder encoder) {
        this(repository, encoder, Clock.systemUTC());
    }

    public LocalAdminService(LocalAdminRepository repository, PasswordEncoder encoder, Clock clock) {
        this.repository = repository;
        this.encoder = encoder;
        this.clock = clock;
    }

    public LocalAdmin create(String username, String password, LocalAdmin.Role role) {
        validateUsername(username);
        validatePassword(password);
        String key = FileLocalAdminRepository.normalize(username);
        if (repository.findByUsername(key).isPresent()) {
            throw new AdminBadRequestException("Administrator already exists: " + key);
        }
        LocalAdmin admin = new LocalAdmin(key, encoder.encode(password), role, true, Instant.now(clock));
        repository.save(admin);
        return admin;
    }

    public void changePassword(String username, String currentPassword, String newPassword) {
        LocalAdmin admin = repository.findByUsername(username)
                .orElseThrow(() -> new AdminBadRequestException("Unknown administrator"));
        if (currentPassword == null || !encoder.matches(currentPassword, admin.passwordHash())) {
            throw new AdminBadRequestException("Current password is incorrect",
                    java.util.Map.of("currentPassword", "Incorrect password"));
        }
        validatePassword(newPassword);
        if (newPassword.equals(currentPassword)) {
            throw new AdminBadRequestException("New password must differ from the current one",
                    java.util.Map.of("newPassword", "Must differ from the current password"));
        }
        repository.save(admin.withPasswordHash(encoder.encode(newPassword)));
    }

    public Optional<LocalAdmin> find(String username) {
        return repository.findByUsername(username);
    }

    public List<LocalAdmin> all() {
        return repository.findAll();
    }

    public boolean hasAny() {
        return repository.count() > 0;
    }

    public boolean passwordMatches(LocalAdmin admin, String rawPassword) {
        return rawPassword != null && encoder.matches(rawPassword, admin.passwordHash());
    }

    /** Burns the same CPU time as a real check; used for unknown users. */
    String dummyHash() {
        return encoder.encode("jja-timing-equalizer");
    }

    PasswordEncoder encoder() {
        return encoder;
    }

    static void validateUsername(String username) {
        if (username == null || !USERNAME.matcher(username.trim()).matches()) {
            throw new AdminBadRequestException(
                    "Username must be 3-64 characters: letters, digits, '.', '_', '-', '@'",
                    java.util.Map.of("username", "Invalid username"));
        }
    }

    static void validatePassword(String password) {
        if (password == null || password.length() < MIN_PASSWORD_LENGTH) {
            throw new AdminBadRequestException(
                    "Password must be at least " + MIN_PASSWORD_LENGTH + " characters",
                    java.util.Map.of("newPassword", "At least " + MIN_PASSWORD_LENGTH + " characters"));
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            throw new AdminBadRequestException(
                    "Password must be at most " + MAX_PASSWORD_BYTES + " bytes",
                    java.util.Map.of("newPassword", "Too long"));
        }
    }
}
