package com.example.webhook.receiver;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import com.example.webhook.HmacSigner;
import com.example.webhook.WebhookProperties;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class SignatureVerifier {

    private final String secret;
    private final Duration tolerance;
    private final Clock clock;

    public SignatureVerifier(WebhookProperties props, Clock clock) {
        this.secret = props.inbound().secret();
        this.tolerance = props.inbound().tolerance();
        this.clock = clock;
    }

    /** Throws 401 unless the signature is valid and the timestamp is inside the replay window. */
    public void verify(String eventId, String timestamp, String signature, byte[] body) {
        if (eventId == null || timestamp == null || signature == null) {
            throw unauthorized("missing X-Event-Id, X-Timestamp or X-Signature-256");
        }
        long epochSeconds;
        try {
            epochSeconds = Long.parseLong(timestamp);
        } catch (NumberFormatException e) {
            throw unauthorized("X-Timestamp must be unix epoch seconds");
        }
        // abs(): a timestamp far in the future is as suspicious as a stale one.
        if (Duration.between(Instant.ofEpochSecond(epochSeconds), clock.instant()).abs().compareTo(tolerance) > 0) {
            throw unauthorized("timestamp outside tolerance window");
        }
        byte[] expected = HmacSigner.sign(secret, eventId, epochSeconds, body).getBytes(StandardCharsets.UTF_8);
        if (!MessageDigest.isEqual(expected, signature.getBytes(StandardCharsets.UTF_8))) {
            throw unauthorized("signature mismatch");
        }
    }

    private static ResponseStatusException unauthorized(String reason) {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, reason);
    }
}
