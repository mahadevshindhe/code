package com.example.tikalabs.lab01;

import java.io.ByteArrayInputStream;
import java.io.IOException;

import org.xml.sax.ContentHandler;
import org.xml.sax.SAXException;

import org.apache.tika.Tika;
import org.apache.tika.config.loader.TikaLoader;
import org.apache.tika.exception.TikaException;
import org.apache.tika.exception.WriteLimitReachedException;
import org.apache.tika.io.TikaInputStream;
import org.apache.tika.metadata.Metadata;
import org.apache.tika.parser.AutoDetectParser;
import org.apache.tika.parser.ParseContext;
import org.apache.tika.sax.BasicContentHandlerFactory;
import org.apache.tika.sax.BasicContentHandlerFactory.HANDLER_TYPE;
import org.apache.tika.sax.BodyContentHandler;

import com.example.tikalabs.common.Fixtures;

public final class Lab01Handlers {

    /** Text plus whether the limit cut it short. */
    public record Limited(String text, boolean truncated) {
    }

    private static final AutoDetectParser PARSER = new AutoDetectParser();

    private Lab01Handlers() {
    }

    /** The facade: one call, plain text, and it closes the stream for you. */
    static String facade(byte[] document) throws IOException, TikaException {
        return new Tika().parseToString(new ByteArrayInputStream(document));
    }

    /** The facade swallows its limit (100,000 characters unless you set one): text is cut silently. */
    static String facade(byte[] document, int maxLength) throws IOException, TikaException {
        return new Tika().parseToString(new ByteArrayInputStream(document), new Metadata(), maxLength);
    }

    /** Same parse, different output: the handler alone decides between text, Markdown, HTML and XHTML. */
    static String render(byte[] document, HANDLER_TYPE type) throws IOException, TikaException, SAXException {
        return parse(document, new BasicContentHandlerFactory(type, -1).createHandler());
    }

    /** What 4.x produces when nobody picks a handler: Markdown, not plain text. */
    static String renderDefault(byte[] document) throws IOException, TikaException, SAXException {
        return parse(document, TikaLoader.loadDefault().loadContentHandlerFactory().createHandler());
    }

    /** BodyContentHandler reports its limit by throwing, but it keeps what it had written. */
    static Limited bodyWithLimit(byte[] document, int limit) throws IOException, TikaException, SAXException {
        BodyContentHandler handler = new BodyContentHandler(limit);
        try {
            parse(document, handler);
            return new Limited(handler.toString(), false);
        } catch (SAXException | TikaException e) {
            if (!WriteLimitReachedException.isWriteLimitReached(e)) {
                throw e;
            }
            return new Limited(handler.toString(), true);
        }
    }

    private static String parse(byte[] document, ContentHandler handler)
            throws IOException, TikaException, SAXException {
        try (TikaInputStream tis = TikaInputStream.get(document)) {
            PARSER.parse(tis, handler, new Metadata(), new ParseContext());
        }
        return handler.toString();
    }

    public static void main(String[] args) throws Exception {
        byte[] html = Fixtures.html();
        System.out.println("== Facade (plain text)\n" + facade(html).strip());
        System.out.println("\n== Default 4.x handler (Markdown)\n" + renderDefault(html).strip());
        System.out.println("\n== XHTML\n" + render(html, HANDLER_TYPE.XML).strip());
        System.out.println("\n== A Word document as Markdown\n"
                + render(Fixtures.docx(), HANDLER_TYPE.MARKDOWN).strip());

        byte[] text = Fixtures.text("0123456789".repeat(5));
        System.out.println("\n== Limits (limit 12 on 50 characters)");
        System.out.println("facade:             '" + facade(text, 12) + "' (no signal that text is missing)");
        System.out.println("BodyContentHandler: " + bodyWithLimit(text, 12));
    }
}
