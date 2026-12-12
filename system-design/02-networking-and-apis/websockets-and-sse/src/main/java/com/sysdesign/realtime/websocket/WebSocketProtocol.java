package com.sysdesign.realtime.websocket;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;

/**
 * The two pieces of RFC 6455 every WebSocket server implements: the HTTP Upgrade handshake
 * and the binary frame format. Frames from browser to server must be masked.
 */
public final class WebSocketProtocol {

    private static final String GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11";

    public static final int OP_TEXT = 0x1;
    public static final int OP_CLOSE = 0x8;
    public static final int OP_PING = 0x9;
    public static final int OP_PONG = 0xA;

    private WebSocketProtocol() {
    }

    public record Frame(boolean fin, int opcode, boolean masked, byte[] payload) {
        public String text() {
            return new String(payload, StandardCharsets.UTF_8);
        }
    }

    /** Sec-WebSocket-Accept = base64(SHA-1(Sec-WebSocket-Key + GUID)): proves the server speaks WebSocket. */
    public static String acceptKey(String clientKey) {
        try {
            byte[] sha1 = MessageDigest.getInstance("SHA-1").digest((clientKey + GUID).getBytes(StandardCharsets.US_ASCII));
            return Base64.getEncoder().encodeToString(sha1);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Encodes one final frame. {@code mask} is null for server-to-client frames, 4 bytes for client-to-server. */
    public static byte[] encode(int opcode, byte[] payload, byte[] mask) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(0x80 | opcode); // FIN + opcode
        int maskBit = mask == null ? 0 : 0x80;
        if (payload.length <= 125) {
            out.write(maskBit | payload.length);
        } else if (payload.length <= 0xFFFF) {
            out.write(maskBit | 126);
            out.write(payload.length >>> 8);
            out.write(payload.length & 0xFF);
        } else {
            out.write(maskBit | 127);
            for (int shift = 56; shift >= 0; shift -= 8) {
                out.write((int) ((long) payload.length >>> shift) & 0xFF);
            }
        }
        if (mask != null) {
            out.writeBytes(mask);
            for (int i = 0; i < payload.length; i++) {
                out.write(payload[i] ^ mask[i % 4]);
            }
        } else {
            out.writeBytes(payload);
        }
        return out.toByteArray();
    }

    public static Frame decode(byte[] bytes) {
        int pos = 0;
        boolean fin = (bytes[pos] & 0x80) != 0;
        int opcode = bytes[pos++] & 0x0F;
        boolean masked = (bytes[pos] & 0x80) != 0;
        long length = bytes[pos++] & 0x7F;
        if (length == 126) {
            length = ((bytes[pos] & 0xFF) << 8) | (bytes[pos + 1] & 0xFF);
            pos += 2;
        } else if (length == 127) {
            length = 0;
            for (int i = 0; i < 8; i++) {
                length = (length << 8) | (bytes[pos++] & 0xFF);
            }
        }
        byte[] mask = null;
        if (masked) {
            mask = new byte[]{bytes[pos], bytes[pos + 1], bytes[pos + 2], bytes[pos + 3]};
            pos += 4;
        }
        byte[] payload = new byte[(int) length];
        for (int i = 0; i < length; i++) {
            payload[i] = masked ? (byte) (bytes[pos + i] ^ mask[i % 4]) : bytes[pos + i];
        }
        return new Frame(fin, opcode, masked, payload);
    }
}
