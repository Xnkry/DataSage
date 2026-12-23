package com.datasage.auth;

import java.time.*;
import java.util.Optional;

public final class Session {
    private final Clock clock;
    private Account account;
    private Instant started, lastActive;
    public Session() { this(Clock.systemUTC()); }
    Session(Clock clock) { this.clock = clock; }
    public void begin(Account account) { this.account = account; started = lastActive = clock.instant(); }
    public Optional<Account> account() {
        if (account != null && (!clock.instant().isBefore(lastActive.plus(Duration.ofMinutes(15)))
                || !clock.instant().isBefore(started.plus(Duration.ofHours(8))))) clear();
        return Optional.ofNullable(account);
    }
    public void touch() { if (account().isPresent()) lastActive = clock.instant(); }
    public void clear() { account = null; started = lastActive = null; }
}
