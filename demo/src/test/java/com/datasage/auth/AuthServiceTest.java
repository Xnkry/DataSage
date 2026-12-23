package com.datasage.auth;

import java.sql.SQLException;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AuthServiceTest {
    private static class Store implements AuthRepository {
        String username, email;
        boolean unavailable;
        @Override public void register(String username, String email, char[] password) throws SQLException {
            if (unavailable) throw new SQLException("sensitive internal connection details");
            this.username = username; this.email = email;
        }
        @Override public Optional<Account> authenticate(String email, char[] password) throws SQLException {
            if (unavailable) throw new SQLException("sensitive internal connection details");
            return Optional.empty();
        }
    }
    @Test void normalizesEmailAndClearsSecrets() throws Exception {
        Store store = new Store(); AuthService service = new AuthService(store);
        char[] password = "my long unique passphrase".toCharArray(), confirmation = password.clone();
        service.signUp("alex", " ALEX@Example.com ", password, confirmation);
        assertEquals("alex@example.com", store.email); assertEquals("alex", store.username);
        assertArrayEquals(new char[password.length], password);
        assertArrayEquals(new char[confirmation.length], confirmation);
    }
    @Test void acceptsTenCharactersAndRejectsNine() throws Exception {
        Store store = new Store(); AuthService service = new AuthService(store);
        assertThrows(AuthException.class, () -> service.signUp("alex", "alex@example.com", "123456789".toCharArray(), "123456789".toCharArray()));
        assertNull(store.email);
        service.signUp("alex", "alex@example.com", "1234567890".toCharArray(), "1234567890".toCharArray());
        assertEquals("alex@example.com", store.email);
    }
    @Test void validatesBeforePersistenceAndClearsSecretsOnFailure() {
        Store store = new Store(); AuthService service = new AuthService(store);
        char[] password = "short".toCharArray();
        assertThrows(AuthException.class, () -> service.signUp("alex", "alex@example.com", password, password.clone()));
        assertArrayEquals(new char[password.length], password); assertNull(store.email);
        assertThrows(AuthException.class, () -> service.signUp("a'; DROP TABLE users;", "alex@example.com", "a long safe passphrase".toCharArray(), "a long safe passphrase".toCharArray()));
        assertThrows(AuthException.class, () -> service.signUp("alex", "invalid email", "a long safe passphrase".toCharArray(), "a long safe passphrase".toCharArray()));
        assertThrows(AuthException.class, () -> service.signUp("alex", "alex@example.com", "a long safe passphrase".toCharArray(), "a different password".toCharArray()));
        assertNull(store.email);
    }
    @Test void errorsDoNotDiscloseDatabaseDetailsOrAccountExistence() {
        Store store = new Store(); AuthService service = new AuthService(store);
        String a = assertThrows(AuthException.class, () -> service.signIn("unknown@example.com", "wrong".toCharArray())).getMessage();
        String b = assertThrows(AuthException.class, () -> service.signIn("known@example.com", "wrong".toCharArray())).getMessage();
        assertEquals(a, b);
        store.unavailable = true;
        String error = assertThrows(AuthException.class, () -> service.signIn("alex@example.com", "wrong".toCharArray())).getMessage();
        assertFalse(error.contains("sensitive"));
    }
}
