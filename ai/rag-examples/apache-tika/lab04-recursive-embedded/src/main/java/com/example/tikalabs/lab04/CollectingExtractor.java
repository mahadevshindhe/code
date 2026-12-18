package com.example.tikalabs.lab04;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import org.xml.sax.ContentHandler;
import org.xml.sax.SAXException;

import org.apache.tika.extractor.ParsingEmbeddedDocumentExtractor;
import org.apache.tika.io.TikaInputStream;
import org.apache.tika.metadata.Metadata;
import org.apache.tika.metadata.TikaCoreProperties;
import org.apache.tika.parser.ParseContext;

/**
 * Keeps the raw bytes of every embedded file and skips executables. It extends the stock
 * extractor instead of implementing the interface so depth, count and deadline limits still apply.
 */
final class CollectingExtractor extends ParsingEmbeddedDocumentExtractor {

    private final Map<String, byte[]> files = new LinkedHashMap<>();

    @Override
    public boolean shouldParseEmbedded(Metadata metadata, ParseContext context) {
        String name = metadata.get(TikaCoreProperties.RESOURCE_NAME_KEY);
        boolean executable = name != null && name.toLowerCase(Locale.ROOT).endsWith(".exe");
        return !executable && super.shouldParseEmbedded(metadata, context);
    }

    @Override
    public void parseEmbedded(TikaInputStream tis, ContentHandler handler, Metadata metadata,
                              ParseContext context, boolean outputHtml) throws SAXException, IOException {
        String name = metadata.get(TikaCoreProperties.RESOURCE_NAME_KEY);
        tis.enableRewind(); // the parser still has to read these bytes after us
        // shortcut: holds every attachment in memory, write to disk for large archives
        // The name comes from the document, so it is a label here and never a file path.
        files.put((files.size() + 1) + ":" + name, tis.readAllBytes());
        tis.rewind();
        super.parseEmbedded(tis, handler, metadata, context, outputHtml);
    }

    Map<String, byte[]> files() {
        return files;
    }
}
