package com.datasage.auth;

import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class OAuthSignInTest {
    @Test void pkceMatchesRfc7636Vector() throws Exception {
        assertEquals("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM",
                OAuthSignIn.challenge("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"));
    }
    @Test void callbackDecodesValuesAndRejectsAmbiguity() {
        assertEquals(Map.of("state", "a+b", "code", "x=y"), OAuthSignIn.query("state=a%2Bb&code=x%3Dy"));
        assertThrows(IllegalArgumentException.class, () -> OAuthSignIn.query("state=one&state=two"));
        assertTrue(OAuthSignIn.query(null).isEmpty());
        var values = Map.of("scope", "openid email", "redirect_uri", "http://127.0.0.1:1234/oauth/callback");
        assertEquals(values, OAuthSignIn.query(OAuthSignIn.form(values)));
    }
}
