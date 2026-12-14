package com.sysdesign.redis.cluster;

import java.nio.charset.StandardCharsets;

/** CRC16-CCITT (XMODEM), the hash Redis Cluster uses: slot = crc16(key) mod 16384. */
public final class Crc16 {

    public static final int SLOTS = 16384;

    private Crc16() {
    }

    public static int crc16(byte[] bytes) {
        int crc = 0;
        for (byte b : bytes) {
            crc ^= (b & 0xff) << 8;
            for (int i = 0; i < 8; i++) {
                crc = (crc & 0x8000) != 0 ? (crc << 1) ^ 0x1021 : crc << 1;
            }
        }
        return crc & 0xffff;
    }

    /** Only the part inside the first {...} is hashed, if non-empty: "{user:42}:cart" and "{user:42}:profile" share a slot. */
    public static int slot(String key) {
        int open = key.indexOf('{');
        if (open >= 0) {
            int close = key.indexOf('}', open + 1);
            if (close > open + 1) {
                key = key.substring(open + 1, close);
            }
        }
        return crc16(key.getBytes(StandardCharsets.UTF_8)) % SLOTS;
    }
}
