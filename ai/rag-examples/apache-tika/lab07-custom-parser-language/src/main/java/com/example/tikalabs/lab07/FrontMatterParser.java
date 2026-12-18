package com.example.tikalabs.lab07;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Set;

import org.xml.sax.ContentHandler;
import org.xml.sax.SAXException;

import org.apache.tika.annotation.TikaComponent;
import org.apache.tika.exception.TikaException;
import org.apache.tika.io.TikaInputStream;
import org.apache.tika.metadata.HttpHeaders;
import org.apache.tika.metadata.KeyPrefix;
import org.apache.tika.metadata.Metadata;
import org.apache.tika.metadata.TikaCoreProperties;
import org.apache.tika.mime.MediaType;
import org.apache.tika.parser.ParseContext;
import org.apache.tika.parser.Parser;
import org.apache.tika.parser.txt.TXTParser;

/**
 * Reads the header itself and hands the body to TXTParser. The annotation registers it twice at
 * build time: in META-INF/services, so default-parser finds it, and by name for JSON configuration.
 */
@TikaComponent(name = "front-matter-parser")
public class FrontMatterParser implements Parser {

    static final MediaType TYPE = MediaType.text("x-front-matter");
    /** Header names come from the file, so they go under a prefix and can never reach tk: keys. */
    static final KeyPrefix PREFIX = KeyPrefix.file("front-matter:", "keys from a front matter header");

    private static final long serialVersionUID = 1L;
    private static final String FENCE = "---\n";

    private final Parser body = new TXTParser();

    @Override
    public Set<MediaType> getSupportedTypes(ParseContext context) {
        return Set.of(TYPE);
    }

    @Override
    public void parse(TikaInputStream tis, ContentHandler handler, Metadata metadata, ParseContext context)
            throws IOException, SAXException, TikaException {
        // shortcut: reads the whole file as UTF-8, stream the body if files get large
        String text = new String(tis.readAllBytes(), StandardCharsets.UTF_8).replace("\r\n", "\n");
        // The search starts on the opening fence's newline, so an empty header is found too.
        int close = text.startsWith(FENCE) ? text.indexOf("\n" + FENCE, FENCE.length() - 1) : -1;
        if (close < 0) {
            throw new TikaException("front matter header is missing its closing ---");
        }

        String header = text.substring(FENCE.length(), Math.max(close, FENCE.length()));
        for (String line : header.split("\n")) {
            int colon = line.indexOf(": "); // a key may contain a colon itself, as in "tk:content: x"
            if (colon < 1) {
                continue;
            }
            String key = line.substring(0, colon).strip();
            String value = line.substring(colon + 1).strip();
            if (key.equals("title")) {
                metadata.set(TikaCoreProperties.TITLE, value);
            } else {
                metadata.add(PREFIX, key, value);
            }
        }

        byte[] remaining = text.substring(close + 1 + FENCE.length()).getBytes(StandardCharsets.UTF_8);
        try (TikaInputStream bodyStream = TikaInputStream.get(remaining)) {
            body.parse(bodyStream, handler, metadata, context);
        }
        metadata.set(HttpHeaders.CONTENT_TYPE, TYPE.toString()); // TXTParser set text/plain
    }
}
