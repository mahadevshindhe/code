package com.sysdesign.grpc.wire;

import java.nio.charset.StandardCharsets;

/** Reads the wire format field by field. Unknown fields can be skipped because the wire type says how long they are. */
public final class ProtoReader {

    public static final class WireFormatException extends RuntimeException {
        public WireFormatException(String message) {
            super(message);
        }
    }

    private final byte[] data;
    private int pos;
    private int lastTag;

    public ProtoReader(byte[] data) {
        this.data = data;
    }

    /** Advances to the next field; returns its number, or 0 at the end of the message. */
    public int nextField() {
        if (pos >= data.length) {
            return 0;
        }
        lastTag = (int) varint();
        return lastTag >>> 3;
    }

    public int wireType() {
        return lastTag & 7;
    }

    public long int64() {
        expect(ProtoWriter.VARINT);
        return varint();
    }

    public long sint64() {
        long n = int64();
        return (n >>> 1) ^ -(n & 1);
    }

    public boolean bool() {
        return int64() != 0;
    }

    public String string() {
        expect(ProtoWriter.LEN);
        int length = (int) varint();
        String s = new String(data, pos, length, StandardCharsets.UTF_8);
        pos += length;
        return s;
    }

    /** What an old client does with a field it has never heard of: skip it and keep going. */
    public void skip() {
        switch (wireType()) {
            case ProtoWriter.VARINT -> varint();
            case ProtoWriter.LEN -> {
                int length = (int) varint(); // read first: "pos += varint()" would use the old pos
                pos += length;
            }
            case 1 -> pos += 8;
            case 5 -> pos += 4;
            default -> throw new WireFormatException("unsupported wire type " + wireType());
        }
    }

    private void expect(int wireType) {
        if (wireType() != wireType) {
            throw new WireFormatException("field " + (lastTag >>> 3) + " has wire type " + wireType() + ", expected " + wireType);
        }
    }

    private long varint() {
        long result = 0;
        for (int shift = 0; shift < 64; shift += 7) {
            if (pos >= data.length) {
                throw new WireFormatException("truncated varint");
            }
            byte b = data[pos++];
            result |= (long) (b & 0x7F) << shift;
            if ((b & 0x80) == 0) {
                return result;
            }
        }
        throw new WireFormatException("varint too long");
    }
}
