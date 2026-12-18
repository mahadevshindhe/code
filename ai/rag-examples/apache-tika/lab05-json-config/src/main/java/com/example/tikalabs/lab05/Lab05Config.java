package com.example.tikalabs.lab05;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;

import org.xml.sax.ContentHandler;
import org.xml.sax.SAXException;

import org.apache.tika.config.EmbeddedLimits;
import org.apache.tika.config.TimeoutLimits;
import org.apache.tika.config.loader.TikaJsonConfig;
import org.apache.tika.config.loader.TikaLoader;
import org.apache.tika.exception.TikaConfigException;
import org.apache.tika.exception.TikaException;
import org.apache.tika.io.TikaInputStream;
import org.apache.tika.metadata.Metadata;
import org.apache.tika.parser.ParseContext;
import org.apache.tika.parser.Parser;
import org.apache.tika.parser.pdf.PDFParserConfig;

import com.example.tikalabs.common.Fixtures;

public final class Lab05Config {

    private Lab05Config() {
    }

    /** Build one loader at startup and reuse it: it caches parsers, detectors and the handler factory. */
    static TikaLoader loader() throws IOException, TikaConfigException {
        try (InputStream in = Lab05Config.class.getResourceAsStream("/tika-config.json")) {
            return loader(in);
        }
    }

    static TikaLoader loader(InputStream json) throws IOException, TikaConfigException {
        return TikaLoader.load(TikaJsonConfig.load(json), Lab05Config.class.getClassLoader());
    }

    static String parse(TikaLoader loader, byte[] document, ParseContext context)
            throws IOException, TikaException, SAXException {
        Parser parser = loader.loadAutoDetectParser();
        ContentHandler handler = loader.loadContentHandlerFactory().createHandler();
        try (TikaInputStream tis = TikaInputStream.get(document)) {
            parser.parse(tis, handler, Metadata.newInstance(context), context);
        }
        return handler.toString().strip().replaceAll("\\s+", " ");
    }

    /** Typed override. It replaces the configured object, so fields you leave unset are library defaults. */
    static ParseContext withConfigObject(TikaLoader loader, int maxPages) throws TikaConfigException {
        PDFParserConfig pdf = new PDFParserConfig();
        pdf.setMaxPages(maxPages);
        ParseContext context = loader.loadParseContext();
        context.set(PDFParserConfig.class, pdf);
        return context;
    }

    /** JSON override, keyed by component name. It is merged over the configured values. */
    static ParseContext withJson(TikaLoader loader, String json) throws TikaConfigException {
        ParseContext context = loader.loadParseContext();
        context.setJsonConfig("pdf-parser", json);
        return context;
    }

    static String loadError(String json) throws IOException {
        try {
            loader(new ByteArrayInputStream(Fixtures.text(json)));
            return "loaded";
        } catch (TikaConfigException e) {
            return e.getMessage();
        }
    }

    public static void main(String[] args) throws Exception {
        TikaLoader loader = loader();
        ParseContext configured = loader.loadParseContext();
        System.out.println("== Loaded from tika-config.json");
        System.out.println("detector: " + loader.loadDetectors().getClass().getSimpleName());
        System.out.println("limits:   " + configured.get(EmbeddedLimits.class));
        System.out.println("timeouts: " + configured.get(TimeoutLimits.class));

        byte[] pdf = Fixtures.pdf("page one", "page two", "page three");
        System.out.println("\n== Same 3-page PDF, three configurations");
        System.out.println("config file (maxPages 1):     " + parse(loader, pdf, configured));
        System.out.println("PDFParserConfig (maxPages 2): " + parse(loader, pdf, withConfigObject(loader, 2)));
        System.out.println("JSON (maxPages -1):           " + parse(loader, pdf, withJson(loader, "{\"maxPages\": -1}")));

        System.out.println("\n== A typo fails at load time");
        System.out.println(loadError("{\"parser\": []}"));
    }
}
