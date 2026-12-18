package com.example.tikalabs.lab04;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.xml.sax.SAXException;

import org.apache.tika.exception.TikaException;
import org.apache.tika.extractor.EmbeddedDocumentExtractor;
import org.apache.tika.io.TikaInputStream;
import org.apache.tika.metadata.HttpHeaders;
import org.apache.tika.metadata.Metadata;
import org.apache.tika.metadata.TikaCoreProperties;
import org.apache.tika.parser.AutoDetectParser;
import org.apache.tika.parser.ParseContext;
import org.apache.tika.parser.RecursiveParserWrapper;
import org.apache.tika.sax.BasicContentHandlerFactory;
import org.apache.tika.sax.BasicContentHandlerFactory.HANDLER_TYPE;
import org.apache.tika.sax.BodyContentHandler;
import org.apache.tika.sax.RecursiveParserWrapperHandler;

import com.example.tikalabs.common.Fixtures;

public final class Lab04Embedded {

    private Lab04Embedded() {
    }

    /** bundle.zip holds a Word file, an email carrying a PDF, and a fake executable. */
    static byte[] bundle() throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("report.docx", Fixtures.docx());
        entries.put("mail.eml", Fixtures.email("numbers.pdf", Fixtures.pdf("Net income: 1234")));
        entries.put("setup.exe", Fixtures.text("MZ pretend binary"));
        return Fixtures.zip(entries);
    }

    /** Everything flattened into one string; which file a sentence came from is lost. */
    static String flat(byte[] document) throws IOException, TikaException, SAXException {
        BodyContentHandler handler = new BodyContentHandler(-1);
        try (TikaInputStream tis = TikaInputStream.get(document)) {
            new AutoDetectParser().parse(tis, handler, new Metadata(), new ParseContext());
        }
        return handler.toString();
    }

    /** One Metadata per document, container first, each with its own text in tk:content. */
    static List<Metadata> recursive(byte[] document) throws IOException, TikaException, SAXException {
        RecursiveParserWrapper wrapper = new RecursiveParserWrapper(new AutoDetectParser());
        RecursiveParserWrapperHandler handler = new RecursiveParserWrapperHandler(
                new BasicContentHandlerFactory(HANDLER_TYPE.TEXT, -1));
        Metadata metadata = new Metadata();
        metadata.set(TikaCoreProperties.RESOURCE_NAME_KEY, "bundle.zip");
        try (TikaInputStream tis = TikaInputStream.get(document)) {
            wrapper.parse(tis, handler, metadata, new ParseContext());
        }
        return handler.getMetadataList();
    }

    /** ParseContext is how a custom extractor reaches every parser in the tree. */
    static Map<String, byte[]> collect(byte[] document) throws IOException, TikaException, SAXException {
        CollectingExtractor extractor = new CollectingExtractor();
        ParseContext context = new ParseContext();
        context.set(EmbeddedDocumentExtractor.class, extractor);
        try (TikaInputStream tis = TikaInputStream.get(document)) {
            new AutoDetectParser().parse(tis, new BodyContentHandler(-1), new Metadata(), context);
        }
        return extractor.files();
    }

    public static void main(String[] args) throws Exception {
        byte[] bundle = bundle();
        System.out.println("== AutoDetectParser: one flat string");
        System.out.println(flat(bundle).strip().replaceAll("\\s*\\n\\s*", " | "));

        System.out.println("\n== RecursiveParserWrapper: one record per document");
        for (Metadata m : recursive(bundle)) {
            String path = m.get(TikaCoreProperties.EMBEDDED_RESOURCE_PATH);
            String text = m.get(TikaCoreProperties.TIKA_CONTENT);
            System.out.printf("depth=%s path=%s type=%s chars=%d%n",
                    m.get(TikaCoreProperties.EMBEDDED_DEPTH), path == null ? "(container)" : path,
                    m.get(HttpHeaders.CONTENT_TYPE), text == null ? 0 : text.strip().length());
        }

        System.out.println("\n== Custom extractor: raw bytes, .exe skipped");
        collect(bundle).forEach((name, bytes) -> System.out.println(name + " (" + bytes.length + " bytes)"));
    }
}
