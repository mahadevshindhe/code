package com.sysdesign.cdn;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

/**
 * Signed URLs (CloudFront signed URLs, Akamai tokens, Cloud CDN signed URLs): the application signs
 * path + expiry with a secret it shares with the CDN; the edge checks the signature without calling
 * the origin, so private content can still be served from cache.
 */
public final class UrlSigner {

    private final SecretKeySpec key;

    public UrlSigner(byte[] secret) {
        this.key = new SecretKeySpec(secret, "HmacSHA256");
    }

    public String sign(String url, Instant expires) {
        String path = URI.create(url).getRawPath();
        long exp = expires.getEpochSecond();
        return url + (url.contains("?") ? "&" : "?") + "expires=" + exp + "&sig=" + mac(path + "|" + exp);
    }

    public boolean verify(String url, Instant now) {
        URI uri = URI.create(url);
        Map<String, String> params = new HashMap<>();
        if (uri.getRawQuery() != null) {
            for (String p : uri.getRawQuery().split("&")) {
                String[] kv = p.split("=", 2);
                params.put(kv[0], kv.length == 2 ? kv[1] : "");
            }
        }
        String exp = params.get("expires"), sig = params.get("sig");
        if (exp == null || sig == null) {
            return false;
        }
        long expires;
        try {
            expires = Long.parseLong(exp);
        } catch (NumberFormatException e) {
            return false;
        }
        String expected = mac(uri.getRawPath() + "|" + expires);
        return MessageDigest.isEqual(expected.getBytes(StandardCharsets.US_ASCII), sig.getBytes(StandardCharsets.US_ASCII)) // constant time
                && now.getEpochSecond() < expires;
    }

    private String mac(String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            return Base64.getUrlEncoder().withoutPadding().encodeToString(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
