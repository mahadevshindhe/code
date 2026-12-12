package com.sysdesign.grpc.wire;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

/**
 * Protocol Buffers wire format, written by hand to show why it is compact:
 * every field is (field number &lt;&lt; 3 | wire type) followed by a varint or a length-prefixed payload.
 * Field names never go on the wire, only numbers.
 */
public final class ProtoWriter {

    public static final int VARINT = 0;
    public static final int LEN = 2;

    private final ByteArrayOutputStream out = new ByteArrayOutputStream();

    /** int32/int64/uint64/bool/enum. Negative values take 10 bytes (two's complement as unsigned). */
    public ProtoWriter int64(int field, long value) {
        if (value != 0) { // proto3: default values are not sent
            tag(field, VARINT);
            varint(value);
        }
        return this;
    }

    /** sint64: zig-zag maps small negatives to small unsigned numbers (-1 -> 1, 1 -> 2). */
    public ProtoWriter sint64(int field, long value) {
        return int64(field, (value << 1) ^ (value >> 63));
    }

    public ProtoWriter bool(int field, boolean value) {
        return int64(field, value ? 1 : 0);
    }

    public ProtoWriter string(int field, String value) {
        if (value != null && !value.isEmpty()) {
            bytes(field, value.getBytes(StandardCharsets.UTF_8));
        }
        return this;
    }

    /** Repeated string: the field is simply written once per element. */
    public ProtoWriter strings(int field, Iterable<String> values) {
        values.forEach(v -> bytes(field, v.getBytes(StandardCharsets.UTF_8)));
        return this;
    }

    public ProtoWriter bytes(int field, byte[] value) {
        tag(field, LEN);
        varint(value.length);
        out.writeBytes(value);
        return this;
    }

    public byte[] toByteArray() {
        return out.toByteArray();
    }

    private void tag(int field, int wireType) {
        varint(((long) field << 3) | wireType);
    }

    /** 7 bits per byte, low bits first; the high bit says "more bytes follow". */
    private void varint(long value) {
        while ((value & ~0x7FL) != 0) {
            out.write((int) ((value & 0x7F) | 0x80));
            value >>>= 7;
        }
        out.write((int) value);
    }
}
