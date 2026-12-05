package com.example.webhook;

import java.time.Duration;

public final class TestProps {

    public static final String INBOUND_SECRET = "test-inbound-secret-0123456789abcdef";

    private TestProps() {
    }

    public static WebhookProperties withRetry(int maxAttempts, Duration base, Duration max) {
        return new WebhookProperties(
                new WebhookProperties.Inbound(INBOUND_SECRET, Duration.ofMinutes(5), 10),
                new WebhookProperties.Outbound("test-outbound-secret-0123456789abcdef", "http://localhost/hooks",
                        maxAttempts, base, max, Duration.ofMinutes(1), 10, Duration.ofSeconds(1), Duration.ofSeconds(1)));
    }
}
