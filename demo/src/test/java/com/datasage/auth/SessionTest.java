package com.datasage.auth;

import java.time.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SessionTest {
    @Test void expiresAtIdleLimitAndCannotBeRevivedByActivity() {
        MutableClock clock = new MutableClock(); Session session = new Session(clock);
        session.begin(new Account(1,"alex","alex@example.com"));
        clock.now = clock.now.plusSeconds(899); assertTrue(session.account().isPresent());
        clock.now = clock.now.plusSeconds(1); session.touch(); assertTrue(session.account().isEmpty());
    }
    @Test void absoluteLimitAppliesDespiteActivityAndSignoutClears() {
        MutableClock clock = new MutableClock(); Session session = new Session(clock);
        session.begin(new Account(1,"alex","alex@example.com"));
        for (int i=0;i<47;i++) { clock.now = clock.now.plusSeconds(600); session.touch(); }
        assertTrue(session.account().isPresent());
        clock.now = clock.now.plusSeconds(600); assertTrue(session.account().isEmpty());
        session.begin(new Account(1,"alex","alex@example.com")); session.clear(); assertTrue(session.account().isEmpty());
    }
    private static final class MutableClock extends Clock {
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return Clock.fixed(now,zone); }
        @Override public Instant instant() { return now; }
    }
}
