package com.datasage.ai;

import java.time.Duration;

/** Safe to display: no provider response bodies, prompts, keys or nested transport exceptions. */
public final class LLMException extends RuntimeException {
    public enum Kind { CONFIGURATION, INVALID_REQUEST, AUTHENTICATION, RATE_LIMIT, UNAVAILABLE, TIMEOUT, NETWORK, INVALID_RESPONSE, REFUSAL }
    private final Kind kind;
    private final Duration retryAfter;
    public LLMException(Kind kind, String message) { this(kind, message, Duration.ZERO); }
    public LLMException(Kind kind, String message, Duration retryAfter) {
        super(message); this.kind = kind; this.retryAfter = retryAfter;
    }
    public Kind kind() { return kind; }
    /** Zero means the server did not provide a usable retry delay. No automatic paid retries. */
    public Duration retryAfter() { return retryAfter; }
}
