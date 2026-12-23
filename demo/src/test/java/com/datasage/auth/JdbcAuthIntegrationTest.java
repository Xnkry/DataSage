package com.datasage.auth;

import com.datasage.config.Database;
import java.sql.*;
import java.util.UUID;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import static org.junit.jupiter.api.Assertions.*;

/** Use a disposable schema; never enabled by default against a developer's accounts. */
@EnabledIfEnvironmentVariable(named="DATASAGE_TEST_DB", matches="true")
class JdbcAuthIntegrationTest {
    private final String suffix = UUID.randomUUID().toString().replace("-", "").substring(0,12);
    private final String name = "test_" + suffix, email = name + "@example.com";
    private static final String PASSWORD = "TenChars1!";
    private AuthService service() { return new AuthService(new JdbcAuthRepository()); }
    @BeforeAll static void requireIsolatedDatabase() {
        assertTrue(System.getenv().getOrDefault("DB_NAME", "").startsWith("datasage_test"), "Integration tests require a disposable datasage_test* schema");
    }
    private void register() throws Exception { service().signUp(name,email,PASSWORD.toCharArray(),PASSWORD.toCharArray()); }
    @Test void persistsHashAndNewRepositoryCanSignIn() throws Exception {
        register(); Account account = service().signIn(email, PASSWORD.toCharArray());
        assertEquals(name,account.username());
        try(Connection c=Database.getConnection();PreparedStatement q=c.prepareStatement("SELECT password_hash, username, email, created_at FROM users WHERE email=?")) {
            q.setString(1,email); try(ResultSet row=q.executeQuery()) { assertTrue(row.next()); assertEquals(name,row.getString("username")); assertEquals(email,row.getString("email")); assertNotNull(row.getTimestamp("created_at")); String hash=row.getString(1); assertTrue(hash.startsWith("pbkdf2-sha256$600000$")); assertFalse(hash.contains(PASSWORD)); }
        }
        assertThrows(AuthException.class, () -> service().signUp(name,email,PASSWORD.toCharArray(),PASSWORD.toCharArray()));
        assertThrows(AuthException.class, () -> service().signIn("x' OR '1'='1@example.com", PASSWORD.toCharArray()));
    }
    @Test void providerAccountPersistsAndCannotBeTakenOverByEmail() throws Exception {
        OAuthAccounts accounts = new OAuthAccounts();
        Account first = accounts.signIn("google", suffix, email);
        Account again = accounts.signIn("google", suffix, "changed_" + email);
        assertEquals(first.id(), again.id());
        assertEquals(email, first.email());
        assertThrows(AuthException.class, () -> accounts.signIn("google", "other_" + suffix, email));
        assertThrows(AuthException.class, () -> service().signIn(email, "!oauth-only".toCharArray()));
        try (Connection c = Database.getConnection(); PreparedStatement q = c.prepareStatement(
                "SELECT COUNT(*) FROM oauth_identities WHERE user_id=?")) {
            q.setLong(1, first.id());
            try (ResultSet row = q.executeQuery()) { assertTrue(row.next()); assertEquals(1, row.getInt(1)); }
        }
        Account other = accounts.signIn("google", "other_" + suffix, "other_" + email);
        assertNotEquals(first.id(), other.id());
        assertThrows(AuthException.class, () -> accounts.signIn("google", "other_" + suffix, null));
    }
    @Test void providerDoesNotLinkAnExistingPasswordAccount() throws Exception {
        register();
        assertThrows(AuthException.class, () -> new OAuthAccounts().signIn("google", suffix, email));
        assertEquals(email, service().signIn(email, PASSWORD.toCharArray()).email());
    }
    @Test void throttlePersistsAcrossInstancesAndRecoversAfterWindow() throws Exception {
        register();
        for(int i=0;i<5;i++) assertThrows(AuthException.class, () -> service().signIn(email,"wrong".toCharArray()));
        assertThrows(AuthException.class, () -> service().signIn(email,PASSWORD.toCharArray()));
        try(Connection c=Database.getConnection();PreparedStatement q=c.prepareStatement("UPDATE auth_attempts SET window_started=CURRENT_TIMESTAMP(6)-INTERVAL 61 SECOND WHERE attempt_key=SHA2(?,256)")) {
            q.setString(1,"login:"+email); assertEquals(1,q.executeUpdate());
        }
        assertEquals(email,service().signIn(email,PASSWORD.toCharArray()).email());
    }
    @Test void concurrentAttemptsCannotBypassLimit() throws Exception {
        register();
        try(ExecutorService pool=Executors.newFixedThreadPool(6)) {
            java.util.List<Callable<Boolean>> calls = new java.util.ArrayList<>();
            for(int i=0;i<6;i++) calls.add(() -> { try { service().signIn(email,"wrong".toCharArray()); return false; } catch(AuthException expected) { return true; } });
            for(Future<Boolean> result:pool.invokeAll(calls)) assertTrue(result.get());
        }
        assertThrows(AuthException.class, () -> service().signIn(email,PASSWORD.toCharArray()));
        try(Connection c=Database.getConnection();PreparedStatement q=c.prepareStatement("SELECT attempts FROM auth_attempts WHERE attempt_key=SHA2(?,256)")) {
            q.setString(1,"login:"+email); try(ResultSet row=q.executeQuery()) { assertTrue(row.next()); assertEquals(5,row.getInt(1)); }
        }
    }
}
