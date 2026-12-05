package com.example.webhook.dispatcher;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import com.example.webhook.TestProps;

import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

class RetryPolicyTest {

    private final RetryPolicy policy =
            new RetryPolicy(TestProps.withRetry(5, Duration.ofSeconds(1), Duration.ofSeconds(30)));

    private static DeliveryResult status(Integer code) {
        return new DeliveryResult(code, null, null, Duration.ZERO);
    }

    @Test
    void classifiesTransientVersusPermanentFailures() {
        assertThat(policy.isRetryable(status(null))).isTrue();   // timeout / connection refused
        assertThat(policy.isRetryable(status(500))).isTrue();
        assertThat(policy.isRetryable(status(503))).isTrue();
        assertThat(policy.isRetryable(status(429))).isTrue();
        assertThat(policy.isRetryable(status(408))).isTrue();
        assertThat(policy.isRetryable(status(400))).isFalse();
        assertThat(policy.isRetryable(status(401))).isFalse();
        assertThat(policy.isRetryable(status(410))).isFalse();
        assertThat(policy.isRetryable(status(301))).isFalse();
    }

    @Test
    void exhaustsAtMaxAttempts() {
        assertThat(policy.isExhausted(4)).isFalse();
        assertThat(policy.isExhausted(5)).isTrue();
    }

    @RepeatedTest(50)
    void backoffDoublesWithJitterAndIsCapped() {
        assertThat(policy.backoff(1, null)).isBetween(Duration.ofMillis(500), Duration.ofSeconds(1));
        assertThat(policy.backoff(3, null)).isBetween(Duration.ofSeconds(2), Duration.ofSeconds(4));
        assertThat(policy.backoff(10, null)).isBetween(Duration.ofSeconds(15), Duration.ofSeconds(30));
        assertThat(policy.backoff(64, null)).isBetween(Duration.ofSeconds(15), Duration.ofSeconds(30));
    }

    @Test
    void honoursLongerRetryAfter() {
        assertThat(policy.backoff(1, Duration.ofSeconds(20))).isEqualTo(Duration.ofSeconds(20));
        assertThat(policy.backoff(3, Duration.ofMillis(1))).isGreaterThanOrEqualTo(Duration.ofSeconds(2));
    }
}
