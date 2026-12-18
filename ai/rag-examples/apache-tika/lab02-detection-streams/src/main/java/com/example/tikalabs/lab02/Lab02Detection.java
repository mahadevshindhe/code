package com.example.tikalabs.lab02;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import org.apache.tika.config.loader.TikaLoader;
import org.apache.tika.detect.Detector;
import org.apache.tika.exception.TikaConfigException;
import org.apache.tika.io.TikaInputStream;
import org.apache.tika.metadata.Metadata;
import org.apache.tika.metadata.TikaCoreProperties;
import org.apache.tika.parser.ParseContext;

import com.example.tikalabs.common.Fixtures;

public final class Lab02Detection {

    private Lab02Detection() {
    }

    /** Either argument may be null: bytes alone, name alone, or both. */
    static String detect(byte[] content, String name) throws IOException, TikaConfigException {
        Detector detector = TikaLoader.loadDefault().loadDetectors();
        Metadata metadata = new Metadata();
        if (name != null) {
            metadata.set(TikaCoreProperties.RESOURCE_NAME_KEY, name);
        }
        if (content == null) {
            return detector.detect(null, metadata, new ParseContext()).toString();
        }
        try (TikaInputStream tis = TikaInputStream.get(content)) {
            return detector.detect(tis, metadata, new ParseContext()).toString();
        }
    }

    /** True when the bytes contradict what the file name claims. */
    static boolean isSpoofed(byte[] content, String name) throws IOException, TikaConfigException {
        return !detect(null, name).equals(detect(content, name));
    }

    /** A stream Tika cannot seek in, like a socket. Byte arrays and files are always rewindable. */
    static TikaInputStream networkStream(byte[] content) {
        InputStream raw = new ByteArrayInputStream(content);
        return TikaInputStream.get(raw);
    }

    /** Reads four bytes, then rewinds; enableRewind() decides whether that can work. */
    static String readThenRewind(byte[] content, boolean enableRewind) throws IOException {
        try (TikaInputStream tis = networkStream(content)) {
            if (enableRewind) {
                tis.enableRewind();
            }
            tis.readNBytes(4);
            try {
                tis.rewind();
                return "rewound, next byte is '" + (char) tis.read() + "'";
            } catch (IOException e) {
                return "IOException: " + e.getMessage();
            }
        }
    }

    static String enableRewindTooLate(byte[] content) throws IOException {
        try (TikaInputStream tis = networkStream(content)) {
            tis.readNBytes(4);
            try {
                tis.enableRewind();
                return "enabled";
            } catch (IOException e) {
                return "IOException: " + e.getMessage();
            }
        }
    }

    /** getPath() writes the stream to a temp file; closing the stream deletes it. */
    static String spool(byte[] content) throws IOException {
        Path path;
        String duringUse;
        try (TikaInputStream tis = networkStream(content)) {
            boolean before = tis.hasFile();
            path = tis.getPath();
            duringUse = "hasFile before=" + before + ", after=" + tis.hasFile() + ", size=" + Files.size(path);
        }
        return duringUse + ", exists after close=" + Files.exists(path);
    }

    public static void main(String[] args) throws Exception {
        byte[] pdf = Fixtures.pdf("hello");
        System.out.println("== Detection");
        print("bytes only", pdf, null);
        print("name only", null, "report.pdf");
        print("PDF named .txt", pdf, "notes.txt");
        print("text named .pdf", Fixtures.text("just words"), "invoice.pdf");
        print("text named .csv", Fixtures.text("a,b\n1,2\n"), "data.csv");
        print("docx named .zip", Fixtures.docx(), "archive.zip");
        System.out.println("invoice.pdf spoofed? " + isSpoofed(Fixtures.text("just words"), "invoice.pdf"));

        System.out.println("\n== Streams");
        System.out.println("passthrough:        " + readThenRewind(pdf, false));
        System.out.println("enableRewind first: " + readThenRewind(pdf, true));
        System.out.println("enableRewind late:  " + enableRewindTooLate(pdf));
        System.out.println("spooling:           " + spool(Fixtures.text("hello")));
    }

    private static void print(String label, byte[] content, String name) throws Exception {
        System.out.printf("%-16s -> %s%n", label, detect(content, name));
    }
}
