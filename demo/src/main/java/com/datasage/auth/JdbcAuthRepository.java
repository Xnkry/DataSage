package com.datasage.auth;

import com.datasage.config.Database;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.sql.*;
import java.util.*;

public final class JdbcAuthRepository implements AuthRepository {
    @FunctionalInterface public interface Connections { Connection open() throws SQLException; }
    private final Connections connections;
    private final PasswordHasher hasher;
    private volatile String dummyHash;
    public JdbcAuthRepository() { this(Database::getConnection, new PasswordHasher()); }
    public JdbcAuthRepository(Connections connections, PasswordHasher hasher) { this.connections = connections; this.hasher = hasher; }

    private String dummyHash() {
        if (dummyHash == null) synchronized (this) {
            if (dummyHash == null) {
                char[] random = UUID.randomUUID().toString().toCharArray();
                try { dummyHash = hasher.hash(random); } finally { Arrays.fill(random, '\0'); }
            }
        }
        return dummyHash;
    }
    @Override public void register(String username, String email, char[] password) throws SQLException, AuthException {
        // Persist a shared registration budget so restarting the app does not bypass it.
        try (Connection connection = connections.open()) {
            connection.setAutoCommit(false);
            if (!takeAttempt(connection, "signup", 10)) {
                connection.commit(); throw new AuthException("Unable to create an account right now. Please wait a minute and try again.");
            }
            connection.commit();
        }
        String hash = hasher.hash(password);
        try (Connection connection = connections.open(); PreparedStatement insert = connection.prepareStatement(
                "INSERT INTO users (username, email, password_hash) VALUES (?, ?, ?)")) {
            insert.setString(1, username); insert.setString(2, email); insert.setString(3, hash); insert.executeUpdate();
        } catch (SQLException ex) {
            if (ex.getErrorCode() == 1062)
                throw new AuthException("Unable to create this account. Try different details or sign in if you already have an account.");
            throw ex;
        }
    }
    @Override public Optional<Account> authenticate(String email, char[] password) throws SQLException {
        String dummy = dummyHash();
        try (Connection connection = connections.open()) {
            connection.setAutoCommit(false);
            try {
                // The row lock serializes attempts across app instances, not just one JVM.
                String key = "login:" + email;
                if (!takeAttempt(connection, key, 5)) { connection.commit(); return Optional.empty(); }
                Account account = null; String stored = dummy;
                try (PreparedStatement query = connection.prepareStatement("SELECT id, username, email, password_hash FROM users WHERE email = ?")) {
                    query.setString(1, email);
                    try (ResultSet result = query.executeQuery()) {
                        if (result.next()) {
                            account = new Account(result.getLong("id"), result.getString("username"), result.getString("email"));
                            stored = result.getString("password_hash");
                        }
                    }
                }
                boolean matches = hasher.verify(password, stored);
                if (matches && account != null) {
                    try (PreparedStatement reset = connection.prepareStatement("DELETE FROM auth_attempts WHERE attempt_key = ?")) {
                        reset.setString(1, fingerprint(key)); reset.executeUpdate();
                    }
                    if (stored.startsWith("$2a$")) {
                        try (PreparedStatement upgrade = connection.prepareStatement("UPDATE users SET password_hash = ? WHERE id = ?")) {
                            upgrade.setString(1, hasher.hash(password)); upgrade.setLong(2, account.id()); upgrade.executeUpdate();
                        }
                    }
                    connection.commit(); return Optional.of(account);
                }
                connection.commit(); return Optional.empty();
            } catch (SQLException | RuntimeException ex) { connection.rollback(); throw ex; }
        }
    }
    private boolean takeAttempt(Connection connection, String key, int limit) throws SQLException {
        String fingerprint = fingerprint(key);
        try (PreparedStatement insert = connection.prepareStatement(
                "INSERT INTO auth_attempts (attempt_key, attempts, window_started) VALUES (?, 0, CURRENT_TIMESTAMP(6)) ON DUPLICATE KEY UPDATE attempt_key = VALUES(attempt_key)")) {
            insert.setString(1, fingerprint); insert.executeUpdate();
        }
        int count; boolean expired;
        try (PreparedStatement select = connection.prepareStatement(
                "SELECT attempts, window_started <= CURRENT_TIMESTAMP(6) - INTERVAL 60 SECOND AS expired FROM auth_attempts WHERE attempt_key = ? FOR UPDATE")) {
            select.setString(1, fingerprint);
            try (ResultSet result = select.executeQuery()) { result.next(); count = result.getInt(1); expired = result.getBoolean(2); }
        }
        if (!expired && count >= limit) return false;
        try (PreparedStatement update = connection.prepareStatement(expired
                ? "UPDATE auth_attempts SET attempts = 1, window_started = CURRENT_TIMESTAMP(6) WHERE attempt_key = ?"
                : "UPDATE auth_attempts SET attempts = attempts + 1 WHERE attempt_key = ?")) {
            update.setString(1, fingerprint); update.executeUpdate();
        }
        return true;
    }
    private String fingerprint(String key) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8))); }
        catch (NoSuchAlgorithmException ex) { throw new IllegalStateException(ex); }
    }
}
