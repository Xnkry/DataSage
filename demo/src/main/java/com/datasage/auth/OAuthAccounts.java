package com.datasage.auth;

import com.datasage.config.Database;
import java.sql.*;
import java.util.UUID;

/** Only called after obtaining the identity directly from the provider over HTTPS. */
public final class OAuthAccounts {
    public Account signIn(String provider, String subject, String email) throws SQLException, AuthException {
        if (!"google".equals(provider) || subject == null
                || !subject.matches("[A-Za-z0-9_-]{1,255}") || email == null
                || email.length() > 254 || !email.contains("@"))
            throw new AuthException("The provider did not return a verified email address.");
        email = AuthService.normalizeEmail(email);
        try (Connection c = Database.getConnection()) {
            c.setAutoCommit(false);
            try {
                Account existing = find(c, provider, subject);
                if (existing != null) { c.commit(); return existing; }
                try (PreparedStatement q = c.prepareStatement("SELECT id FROM users WHERE email=?")) {
                    q.setString(1, email);
                    try (ResultSet r = q.executeQuery()) {
                        if (r.next()) throw new AuthException("An account already uses this email. Sign in using its original method.");
                    }
                }
                String username = provider + "_" + UUID.randomUUID().toString().replace("-", "").substring(0, 24);
                long id;
                try (PreparedStatement q = c.prepareStatement(
                        "INSERT INTO users (username,email,password_hash) VALUES (?,?,'!oauth-only')", Statement.RETURN_GENERATED_KEYS)) {
                    q.setString(1, username); q.setString(2, email); q.executeUpdate();
                    try (ResultSet r = q.getGeneratedKeys()) { r.next(); id = r.getLong(1); }
                }
                try (PreparedStatement q = c.prepareStatement("INSERT INTO oauth_identities (provider,subject,user_id) VALUES (?,?,?)")) {
                    q.setString(1, provider); q.setString(2, subject); q.setLong(3, id); q.executeUpdate();
                }
                c.commit(); return new Account(id, username, email);
            } catch (SQLException ex) {
                c.rollback();
                if (ex.getErrorCode() == 1062) {
                    Account existing = find(c, provider, subject);
                    if (existing != null) return existing;
                    throw new AuthException("An account already uses this email. Sign in using its original method.");
                }
                throw ex;
            } catch (AuthException | RuntimeException ex) { c.rollback(); throw ex; }
        }
    }
    private Account find(Connection c, String provider, String subject) throws SQLException {
        try (PreparedStatement q = c.prepareStatement("SELECT u.id,u.username,u.email FROM users u JOIN oauth_identities o ON o.user_id=u.id WHERE o.provider=? AND o.subject=?")) {
            q.setString(1, provider); q.setString(2, subject);
            try (ResultSet r = q.executeQuery()) {
                return r.next() ? new Account(r.getLong(1), r.getString(2), r.getString(3)) : null;
            }
        }
    }
}
