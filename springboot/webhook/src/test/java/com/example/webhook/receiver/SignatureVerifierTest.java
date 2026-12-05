package com.example.webhook.receiver;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import com.example.webhook.HmacSigner;
import com.example.webhook.TestProps;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class SignatureVerifierTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");
    private static final byte[] BODY = "{\"type\":\"order.created\"}".getBytes(StandardCharsets.UTF_8);

    private final SignatureVerifier verifier = new SignatureVerifier(
            TestProps.withRetry(3, Duration.ofSeconds(1), Duration.ofSeconds(10)), Clock.fixed(NOW, ZoneOffset.UTC));

    private static String sign(String id, long ts, byte[] body) {
        return HmacSigner.sign(TestProps.INBOUND_SECRET, id, ts, body);
    }

    @Test
    void acceptsValidSignatureInsideWindow() {
        long ts = NOW.minusSeconds(299).getEpochSecond();
        assertThatCode(() -> verifier.verify("evt-1", Long.toString(ts), sign("evt-1", ts, BODY), BODY))
                .doesNotThrowAnyException();
    }

    @Test
    void rejectsTamperedBody() {
        long ts = NOW.getEpochSecond();
        byte[] tampered = "{\"type\":\"order.refunded\"}".getBytes(StandardCharsets.UTF_8);
        assertRejected("evt-1", Long.toString(ts), sign("evt-1", ts, BODY), tampered, "signature mismatch");
    }

    @Test
    void rejectsBodyReplayedUnderNewEventId() {
        long ts = NOW.getEpochSecond();
        assertRejected("evt-2", Long.toString(ts), sign("evt-1", ts, BODY), BODY, "signature mismatch");
    }

    @Test
    void rejectsStaleAndFutureTimestamps() {
        long stale = NOW.minusSeconds(301).getEpochSecond();
        long future = NOW.plusSeconds(301).getEpochSecond();
        assertRejected("evt-1", Long.toString(stale), sign("evt-1", stale, BODY), BODY, "tolerance");
        assertRejected("evt-1", Long.toString(future), sign("evt-1", future, BODY), BODY, "tolerance");
    }

    @Test
    void rejectsMissingOrMalformedHeaders() {
        assertRejected("evt-1", null, "sha256=00", BODY, "missing");
        assertRejected("evt-1", "yesterday", "sha256=00", BODY, "epoch");
    }

    private void assertRejected(String id, String ts, String sig, byte[] body, String reason) {
        assertThatThrownBy(() -> verifier.verify(id, ts, sig, body))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> {
                    org.assertj.core.api.Assertions.assertThat(e.getStatusCode().value()).isEqualTo(401);
                    org.assertj.core.api.Assertions.assertThat(e.getReason()).contains(reason);
                });
    }
}
