package com.example.tikalabs.lab07;

import java.io.IOException;

import org.xml.sax.ContentHandler;
import org.xml.sax.SAXException;

import org.apache.tika.exception.TikaException;
import org.apache.tika.io.TikaInputStream;
import org.apache.tika.language.detect.LanguageHandler;
import org.apache.tika.language.detect.LanguageResult;
import org.apache.tika.metadata.Metadata;
import org.apache.tika.metadata.TikaCoreProperties;
import org.apache.tika.parser.ParseContext;
import org.apache.tika.parser.Parser;
import org.apache.tika.parser.ParserDecorator;
import org.apache.tika.sax.BodyContentHandler;
import org.apache.tika.sax.TeeContentHandler;

/** Wraps any parser and records the language of the text it produced, in a single pass. */
public class LanguageParser extends ParserDecorator {

    private static final long serialVersionUID = 1L;

    public LanguageParser(Parser parser) {
        super(parser);
    }

    @Override
    public void parse(TikaInputStream tis, ContentHandler handler, Metadata metadata, ParseContext context)
            throws IOException, SAXException, TikaException {
        LanguageHandler language = new LanguageHandler();
        super.parse(tis, new TeeContentHandler(handler, new BodyContentHandler(language)), metadata, context);

        LanguageResult result = language.getLanguage();
        metadata.add(TikaCoreProperties.TIKA_DETECTED_LANGUAGE, result.getLanguage());
        metadata.add(TikaCoreProperties.TIKA_DETECTED_LANGUAGE_CONFIDENCE, result.getConfidence().name());
    }
}
