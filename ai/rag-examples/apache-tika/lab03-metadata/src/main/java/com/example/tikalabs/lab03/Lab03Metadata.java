package com.example.tikalabs.lab03;

import java.io.IOException;
import java.util.Arrays;
import java.util.Map;
import java.util.TreeMap;

import org.xml.sax.SAXException;

import org.apache.tika.exception.TikaException;
import org.apache.tika.io.TikaInputStream;
import org.apache.tika.metadata.HttpHeaders;
import org.apache.tika.metadata.KeyPrefix;
import org.apache.tika.metadata.Metadata;
import org.apache.tika.metadata.TikaCoreProperties;
import org.apache.tika.metadata.writelimiter.MetadataWriteLimiterFactory;
import org.apache.tika.metadata.writelimiter.StandardMetadataLimiterFactory;
import org.apache.tika.parser.AutoDetectParser;
import org.apache.tika.parser.ParseContext;
import org.apache.tika.sax.BodyContentHandler;

import com.example.tikalabs.common.Fixtures;

public final class Lab03Metadata {

    /** The route for names you do not control. Declare it once: the prefix registry is static. */
    static final KeyPrefix CRM = KeyPrefix.tool("crm:", "fields copied from the CRM export");

    private Lab03Metadata() {
    }

    static Metadata extract(byte[] document, ParseContext context)
            throws IOException, TikaException, SAXException {
        // newInstance(context) picks up a configured write limiter; new Metadata() would ignore it.
        Metadata metadata = Metadata.newInstance(context);
        try (TikaInputStream tis = TikaInputStream.get(document)) {
            new AutoDetectParser().parse(tis, new BodyContentHandler(-1), metadata, context);
        }
        return metadata;
    }

    /** Writes a key by name and reports whether Tika's reserved-namespace guard allowed it. */
    static String tryStringWrite(String key) {
        try {
            new Metadata().set(key, "forged");
            return "accepted";
        } catch (IllegalArgumentException e) {
            return "rejected: " + e.getMessage();
        }
    }

    static ParseContext limitValuesTo(int maxFieldSize) {
        StandardMetadataLimiterFactory limiter = new StandardMetadataLimiterFactory();
        limiter.setMaxFieldSize(maxFieldSize);
        ParseContext context = new ParseContext();
        context.set(MetadataWriteLimiterFactory.class, limiter);
        return context;
    }

    static Map<String, String> sorted(Metadata metadata) {
        Map<String, String> result = new TreeMap<>();
        for (String name : metadata.names()) {
            result.put(name, Arrays.toString(metadata.getValues(name)));
        }
        return result;
    }

    public static void main(String[] args) throws Exception {
        Metadata docx = extract(Fixtures.docx(), new ParseContext());
        System.out.println("== Typed properties");
        System.out.println("title:   " + docx.get(TikaCoreProperties.TITLE));
        System.out.println("creator: " + docx.get(TikaCoreProperties.CREATOR));
        System.out.println("created: " + docx.getDate(TikaCoreProperties.CREATED).toInstant());
        System.out.println("type:    " + docx.get(HttpHeaders.CONTENT_TYPE));

        System.out.println("\n== Every key (Tika asserts the tk: keys; most others come from the file)");
        sorted(docx).forEach((k, v) -> System.out.println(k + " = " + v));

        System.out.println("\n== Write guards");
        System.out.println("tk:content     " + tryStringWrite("tk:content"));
        System.out.println("X-TIKA:content " + tryStringWrite("X-TIKA:content"));
        System.out.println("my-app:owner   " + tryStringWrite("my-app:owner"));

        Metadata mine = new Metadata();
        mine.set(TikaCoreProperties.RESOURCE_NAME_KEY, "report.docx");
        mine.add(CRM, "tk:content", "harmless here");
        System.out.println("Property and KeyPrefix routes: " + sorted(mine));

        Metadata limited = extract(Fixtures.docx(), limitValuesTo(10));
        System.out.println("\n== Limiter: maxFieldSize 10");
        System.out.println("title:     " + limited.get(TikaCoreProperties.TITLE));
        System.out.println("truncated: " + limited.get(TikaCoreProperties.TRUNCATED_METADATA));
    }
}
