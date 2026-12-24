package com.sysdesign.blob;

import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Presigned URLs: the application signs "this method, on this key, until this time" with a secret it
 * shares with the store, so the client can talk to the store directly without credentials.
 * shortcut: AWS SigV4 also signs host, region, date and chosen headers; use the SDK's S3Presigner.
 */
public final class UrlSigner {

    private static final Pattern QUERY = Pattern.compile("expires=(\\d{1,12})&signature=([0-9a-f]{64})");

    private final String host;
    private final SecretKeySpec secret;

    public UrlSigner(String host, byte[] secret) {
        this.host = host;
        this.secret = new SecretKeySpec(secret, "HmacSHA256");
    }

    public String presign(String method, String key, Instant now, Duration validFor) {
        long expires = now.plus(validFor).getEpochSecond();
        try {
            String path = new URI("https", host, "/" + key, null).getRawPath();
            String signature = HexFormat.of().formatHex(sign(method, path, expires));
            return "https://" + host + path + "?expires=" + expires + "&signature=" + signature;
        } catch (URISyntaxException e) {
            throw new IllegalArgumentException("invalid key: " + key, e);
        }
    }

    /** What the store does on every request: recompute the signature, compare, check the clock. */
    public boolean verify(String method, String url, Instant now) {
        URI uri;
        try {
            uri = new URI(url);
        } catch (URISyntaxException e) {
            return false;
        }
        Matcher query = QUERY.matcher(uri.getRawQuery() == null ? "" : uri.getRawQuery());
        if (!query.matches()) {
            return false;
        }
        long expires = Long.parseLong(query.group(1));
        byte[] given = HexFormat.of().parseHex(query.group(2));
        // isEqual is constant-time: response timing must not reveal how much of a guess was right
        return MessageDigest.isEqual(given, sign(method, uri.getRawPath(), expires))
                && now.getEpochSecond() < expires;
    }

    private byte[] sign(String method, String rawPath, long expires) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(secret);
            return mac.doFinal((method + "\n" + rawPath + "\n" + expires).getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
