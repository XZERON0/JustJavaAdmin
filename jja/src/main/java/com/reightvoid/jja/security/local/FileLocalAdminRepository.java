package com.reightvoid.jja.security.local;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.locks.ReentrantReadWriteLock;

/**
 * Keeps local administrators in a small tab-separated file, separate from the
 * application's database. Writes are atomic (temp file + move) and the file is
 * created with owner-only permissions where the file system supports them.
 *
 * Line format: username TAB bcryptHash TAB ROLE TAB enabled TAB createdAtIso
 */
public class FileLocalAdminRepository implements LocalAdminRepository {

    private static final String HEADER = "# JJA local administrators (BCrypt hashes). Do not edit while the app runs.";

    private final Path file;
    private final ReentrantReadWriteLock lock = new ReentrantReadWriteLock();
    private final Map<String, LocalAdmin> admins = new LinkedHashMap<>();

    public FileLocalAdminRepository(Path file) {
        this.file = file.toAbsolutePath();
        load();
    }

    public Path file() {
        return file;
    }

    @Override
    public Optional<LocalAdmin> findByUsername(String username) {
        lock.readLock().lock();
        try {
            return Optional.ofNullable(admins.get(normalize(username)));
        } finally {
            lock.readLock().unlock();
        }
    }

    @Override
    public List<LocalAdmin> findAll() {
        lock.readLock().lock();
        try {
            return List.copyOf(admins.values());
        } finally {
            lock.readLock().unlock();
        }
    }

    @Override
    public void save(LocalAdmin admin) {
        String key = normalize(admin.username());
        LocalAdmin stored = new LocalAdmin(key, admin.passwordHash(), admin.role(), admin.enabled(), admin.createdAt());
        lock.writeLock().lock();
        try {
            LocalAdmin previous = admins.put(key, stored);
            try {
                persist();
            } catch (RuntimeException e) {
                // keep memory and disk consistent
                if (previous == null) {
                    admins.remove(key);
                } else {
                    admins.put(key, previous);
                }
                throw e;
            }
        } finally {
            lock.writeLock().unlock();
        }
    }

    static String normalize(String username) {
        return username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
    }

    // ---- file handling ----

    private void load() {
        if (!Files.exists(file)) {
            return;
        }
        try {
            List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
            int n = 0;
            for (String line : lines) {
                n++;
                if (line.isBlank() || line.startsWith("#")) {
                    continue;
                }
                String[] p = line.split("\t", -1);
                if (p.length != 5) {
                    throw new IllegalStateException("JJA: " + file + " line " + n + " is malformed");
                }
                try {
                    admins.put(p[0], new LocalAdmin(p[0], p[1], LocalAdmin.Role.valueOf(p[2]),
                            Boolean.parseBoolean(p[3]), Instant.parse(p[4])));
                } catch (RuntimeException e) {
                    throw new IllegalStateException("JJA: " + file + " line " + n + " is malformed", e);
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("JJA: cannot read " + file, e);
        }
    }

    private void persist() {
        try {
            Path dir = file.getParent();
            if (dir != null && !Files.exists(dir)) {
                Files.createDirectories(dir);
                restrict(dir, "rwx------");
            }
            List<String> out = new ArrayList<>();
            out.add(HEADER);
            for (LocalAdmin a : admins.values()) {
                out.add(String.join("\t", a.username(), a.passwordHash(), a.role().name(),
                        Boolean.toString(a.enabled()), a.createdAt().toString()));
            }
            Path tmp = Files.createTempFile(dir, "local-admins", ".tmp");
            try {
                restrict(tmp, "rw-------");
                Files.write(tmp, out, StandardCharsets.UTF_8);
                try {
                    Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException e) {
                    Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                Files.deleteIfExists(tmp);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("JJA: cannot write " + file, e);
        }
    }

    private static void restrict(Path path, String perms) {
        try {
            Files.setPosixFilePermissions(path, PosixFilePermissions.fromString(perms));
        } catch (UnsupportedOperationException | IOException ignored) {
            // non-POSIX file system (Windows): rely on the user profile ACLs
        }
    }
}
