package com.example.webhook;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.HexFormat;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Signs {@code eventId.timestamp.body} with HMAC-SHA256 (the Standard Webhooks layout).
 * The event id is inside the MAC so a replayed body cannot be re-sent under a fresh id to dodge deduplication.
 */
public final class HmacSigner {

    public static final String PREFIX = "sha256=";

    private HmacSigner() {
    }

    public static String sign(String secret, String eventId, long epochSeconds, byte[] body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            mac.update((eventId + "." + epochSeconds + ".").getBytes(StandardCharsets.UTF_8));
            mac.update(body);
            return PREFIX + HexFormat.of().formatHex(mac.doFinal());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA256 unavailable", e);
        }
    }
}
