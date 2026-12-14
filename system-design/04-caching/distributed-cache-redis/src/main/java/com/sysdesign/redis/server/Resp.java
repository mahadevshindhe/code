package com.sysdesign.redis.server;

import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * RESP2, the Redis wire protocol: "+OK\r\n", "-ERR ...\r\n", ":42\r\n", "$5\r\nhello\r\n",
 * "$-1\r\n" (nil), "*2\r\n..." (array). Commands are arrays of bulk strings.
 */
public final class Resp {

    private Resp() {
    }

    public static void writeCommand(OutputStream out, String... args) throws IOException {
        out.write(("*" + args.length + "\r\n").getBytes(StandardCharsets.US_ASCII));
        for (String a : args) {
            writeBulk(out, a);
        }
    }

    public static void writeReply(OutputStream out, Object reply) throws IOException {
        switch (reply) {
            case null -> out.write("$-1\r\n".getBytes(StandardCharsets.US_ASCII));
            case MiniRedis.Status st -> out.write(("+" + st.text() + "\r\n").getBytes(StandardCharsets.UTF_8));
            case RedisException e -> out.write(("-" + e.getMessage() + "\r\n").getBytes(StandardCharsets.UTF_8));
            case Long n -> out.write((":" + n + "\r\n").getBytes(StandardCharsets.US_ASCII));
            case String s -> writeBulk(out, s);
            case List<?> list -> {
                out.write(("*" + list.size() + "\r\n").getBytes(StandardCharsets.US_ASCII));
                for (Object o : list) {
                    writeReply(out, o);
                }
            }
            default -> throw new IllegalArgumentException("cannot encode " + reply.getClass());
        }
    }

    /** Reads one command; returns null at end of stream. */
    public static List<String> readCommand(InputStream in) throws IOException {
        int first = in.read();
        if (first == -1) {
            return null;
        }
        if (first != '*') {
            throw new IOException("expected an array of bulk strings, got '" + (char) first + "'");
        }
        int n = Integer.parseInt(readLine(in));
        List<String> args = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            if (in.read() != '$') {
                throw new IOException("expected a bulk string");
            }
            args.add(readBulkBody(in, Integer.parseInt(readLine(in))));
        }
        return args;
    }

    /** Reads one reply; error replies come back as RedisException values. */
    public static Object readReply(InputStream in) throws IOException {
        int type = in.read();
        if (type == -1) {
            throw new EOFException("connection closed");
        }
        String line = readLine(in);
        return switch (type) {
            case '+' -> new MiniRedis.Status(line);
            case '-' -> new RedisException(line);
            case ':' -> Long.parseLong(line);
            case '$' -> readBulkBody(in, Integer.parseInt(line));
            case '*' -> {
                int n = Integer.parseInt(line);
                if (n < 0) {
                    yield null;
                }
                List<Object> list = new ArrayList<>(n);
                for (int i = 0; i < n; i++) {
                    list.add(readReply(in));
                }
                yield list;
            }
            default -> throw new IOException("unknown reply type '" + (char) type + "'");
        };
    }

    private static void writeBulk(OutputStream out, String s) throws IOException {
        byte[] bytes = s.getBytes(StandardCharsets.UTF_8);
        out.write(("$" + bytes.length + "\r\n").getBytes(StandardCharsets.US_ASCII));
        out.write(bytes);
        out.write("\r\n".getBytes(StandardCharsets.US_ASCII));
    }

    private static String readBulkBody(InputStream in, int len) throws IOException {
        if (len < 0) {
            return null;
        }
        byte[] bytes = in.readNBytes(len);
        if (bytes.length != len || in.read() != '\r' || in.read() != '\n') {
            throw new EOFException("truncated bulk string");
        }
        return new String(bytes, StandardCharsets.UTF_8);
    }

    private static String readLine(InputStream in) throws IOException {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        int b;
        while ((b = in.read()) != '\r') {
            if (b == -1) {
                throw new EOFException("connection closed mid-line");
            }
            buf.write(b);
        }
        if (in.read() != '\n') {
            throw new IOException("expected LF after CR");
        }
        return buf.toString(StandardCharsets.UTF_8);
    }
}
