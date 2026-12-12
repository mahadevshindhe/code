package com.sysdesign.http.compression;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.zip.GZIPOutputStream;

/** What Content-Encoding: gzip buys you: a lot for text, nothing for data that is already compressed. */
public final class Compression {

    private Compression() {
    }

    public static byte[] gzip(byte[] input) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (GZIPOutputStream gzip = new GZIPOutputStream(bytes)) {
            gzip.write(input);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return bytes.toByteArray();
    }

    /** Compressed size / original size; below 1 means it got smaller. */
    public static double ratio(byte[] input) {
        return (double) gzip(input).length / input.length;
    }
}
