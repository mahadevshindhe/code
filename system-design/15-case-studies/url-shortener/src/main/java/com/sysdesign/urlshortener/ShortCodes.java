package com.sysdesign.urlshortener;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Turns a sequential id into a 7-character base62 code.
 *
 * <p>A keyed Feistel network shuffles the ids first. It is a permutation, so different ids always give
 * different codes, but without the secret the next code cannot be predicted from earlier ones.
 */
@Component
public class ShortCodes {

    static final int LENGTH = 7;
    static final long CAPACITY = 3_521_614_606_208L; // 62^7

    private static final String ALPHABET = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz";
    private static final int HALF_BITS = 21; // 2^42 is the smallest even-width range above 62^7
    private static final long HALF_MASK = (1L << HALF_BITS) - 1;
    private static final int ROUNDS = 4;

    private final SecretKeySpec key;

    public ShortCodes(@Value("${app.code-secret}") String secret) {
        this.key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    public String encode(long id) {
        if (id < 0 || id >= CAPACITY) {
            throw new IllegalArgumentException("id out of range: " + id);
        }
        long n = id;
        do {
            n = shuffle(n);
        } while (n >= CAPACITY); // cycle walking: reshuffle until back in range, which keeps the mapping unique

        char[] code = new char[LENGTH];
        for (int i = LENGTH - 1; i >= 0; i--) {
            code[i] = ALPHABET.charAt((int) (n % 62));
            n /= 62;
        }
        return new String(code);
    }

    private long shuffle(long n) {
        long left = n >>> HALF_BITS;
        long right = n & HALF_MASK;
        for (int round = 0; round < ROUNDS; round++) {
            long next = left ^ (hmac(round, right) & HALF_MASK);
            left = right;
            right = next;
        }
        return left << HALF_BITS | right;
    }

    private long hmac(int round, long half) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            byte[] input = ByteBuffer.allocate(12).putInt(round).putLong(half).array();
            return ByteBuffer.wrap(mac.doFinal(input)).getLong();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
