package com.example.reactivecommerce.platform.error;

import java.time.Duration;

/** HTTP 429. The global handler turns {@link #retryAfter()} into a {@code Retry-After} header. */
public final class RateLimitedException extends ApplicationException {

    private final Duration retryAfter;

    public RateLimitedException(String message, Duration retryAfter) {
        super(ErrorCode.RATE_LIMITED, message, null, false);
        this.retryAfter = retryAfter;
    }

    public Duration retryAfter() {
        return retryAfter;
    }
}
