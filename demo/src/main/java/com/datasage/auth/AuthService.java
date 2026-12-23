package com.datasage.auth;

import java.sql.SQLException;
import java.util.*;

public final class AuthService {
    private final AuthRepository repository;
    public AuthService(AuthRepository repository) { this.repository = repository; }
    public void signUp(String username, String email, char[] password, char[] confirmation) throws AuthException {
        try {
            String normalized = normalizeEmail(email);
            String name = username == null ? "" : username.strip();
            if (!name.matches("[A-Za-z0-9][A-Za-z0-9_.-]{2,39}"))
                throw new AuthException("Use 3–40 characters for your username: letters, numbers, dots, dashes or underscores.");
            if (!validEmail(normalized)) throw new AuthException("Enter a valid email address.");
            if (password == null || password.length < 10 || password.length > 128)
                throw new AuthException("Use a passphrase of 10–128 characters.");
            if (new String(password).isBlank()) throw new AuthException("Choose a passphrase that is not only spaces.");
            if (!Arrays.equals(password, confirmation)) throw new AuthException("Your passwords do not match.");
            repository.register(name, normalized, password);
        } catch (SQLException ex) { throw unavailable(); }
        finally { clear(password); clear(confirmation); }
    }
    public Account signIn(String email, char[] password) throws AuthException {
        try {
            String normalized = normalizeEmail(email);
            if (!validEmail(normalized) || password == null || password.length == 0 || password.length > 128)
                throw rejected();
            return repository.authenticate(normalized, password).orElseThrow(AuthService::rejected);
        } catch (SQLException ex) { throw unavailable(); }
        finally { clear(password); }
    }
    public static String normalizeEmail(String email) { return email == null ? "" : email.strip().toLowerCase(Locale.ROOT); }
    private static boolean validEmail(String email) {
        return email.length() <= 254 && email.matches("[A-Za-z0-9.!#$%&'*+/=?^_`{|}~-]+@[A-Za-z0-9](?:[A-Za-z0-9-]*[A-Za-z0-9])?(?:\\.[A-Za-z0-9](?:[A-Za-z0-9-]*[A-Za-z0-9])?)+");
    }
    private static AuthException rejected() {
        return new AuthException("Unable to sign in. Check your email and password, or wait a minute if you recently tried several times.");
    }
    private static AuthException unavailable() {
        return new AuthException("Account service is unavailable. Please check the database setup and try again.");
    }
    private static void clear(char[] value) { if (value != null) Arrays.fill(value, '\0'); }
}
