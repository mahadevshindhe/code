package com.example.webhook.dispatcher;

import java.time.Duration;
import java.util.concurrent.ThreadLocalRandom;

import com.example.webhook.WebhookProperties;

import org.springframework.stereotype.Component;

@Component
class RetryPolicy {

    private final int maxAttempts;
    private final long baseMillis;
    private final long maxMillis;

    RetryPolicy(WebhookProperties props) {
        this.maxAttempts = props.outbound().maxAttempts();
        this.baseMillis = props.outbound().baseDelay().toMillis();
        this.maxMillis = props.outbound().maxDelay().toMillis();
    }

    /**
     * Network errors, 408, 429 and 5xx are transient. Other 4xx mean the receiver rejected the
     * payload and will keep rejecting it; 3xx is not followed, since redirects are an SSRF vector.
     */
    boolean isRetryable(DeliveryResult result) {
        Integer code = result.statusCode();
        return code == null || code == 408 || code == 429 || code >= 500;
    }

    boolean isExhausted(int attemptsMade) {
        return attemptsMade >= maxAttempts;
    }

    /**
     * Exponential backoff with "equal jitter": half the window is fixed, half random. Full jitter
     * (0..cap) spreads load slightly better but can retry a struggling receiver almost immediately.
     * A receiver's Retry-After is honoured when it asks for longer.
     */
    Duration backoff(int attemptsMade, Duration retryAfter) {
        long exp = baseMillis << Math.min(attemptsMade - 1, 30);
        long cap = Math.min(maxMillis, exp < 0 ? maxMillis : exp);
        long half = cap / 2;
        long delay = half + ThreadLocalRandom.current().nextLong(cap - half + 1);
        return retryAfter != null && retryAfter.toMillis() > delay ? retryAfter : Duration.ofMillis(delay);
    }
}
