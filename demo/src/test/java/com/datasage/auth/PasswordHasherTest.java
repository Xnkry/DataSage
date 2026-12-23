package com.datasage.auth;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PasswordHasherTest {
    private final PasswordHasher hasher = new PasswordHasher();
    @Test void saltsEveryPasswordAndRejectsWrongPassword() {
        char[] password = "a long and memorable passphrase".toCharArray();
        String first = hasher.hash(password), second = hasher.hash(password);
        assertNotEquals(first, second);
        assertTrue(first.startsWith("pbkdf2-sha256$600000$"));
        assertFalse(first.contains(new String(password)));
        assertTrue(hasher.verify(password, first));
        assertFalse(hasher.verify("incorrect password".toCharArray(), first));
    }
    @Test void preservesUnicodeAndLongPasswordsWithoutBcryptTruncation() {
        char[] password = ("é".repeat(50) + "a long unique ending").toCharArray();
        String hash = hasher.hash(password);
        assertTrue(hasher.verify(password, hash));
        assertFalse(hasher.verify(("é".repeat(50) + "different ending").toCharArray(), hash));
    }
    @Test void rejectsMalformedAndExcessiveWorkFactorRecords() {
        for (String hash : new String[]{"plaintext", "pbkdf2-sha256$999999999$AA==$AA==", "pbkdf2-sha256$600000$bad$bad", "$2a$31$"})
            assertFalse(hasher.verify("anything".toCharArray(), hash));
    }
}
