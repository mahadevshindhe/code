package com.example.tikalabs.lab07;

import java.io.IOException;
import java.util.List;

import org.xml.sax.SAXException;

import org.apache.tika.exception.TikaException;
import org.apache.tika.io.TikaInputStream;
import org.apache.tika.language.detect.LanguageDetector;
import org.apache.tika.language.detect.LanguageResult;
import org.apache.tika.metadata.HttpHeaders;
import org.apache.tika.metadata.Metadata;
import org.apache.tika.metadata.TikaCoreProperties;
import org.apache.tika.parser.AutoDetectParser;
import org.apache.tika.parser.ParseContext;
import org.apache.tika.sax.BodyContentHandler;

import com.example.tikalabs.common.Fixtures;

public final class Lab07Custom {

    static final String ENGLISH = "The committee met on Tuesday to discuss the budget for the new library, "
            + "and everyone agreed that the old building should be repaired before winter.";
    static final String FRENCH = "Le comité s'est réuni mardi pour discuter du budget de la nouvelle "
            + "bibliothèque, et tout le monde a convenu que l'ancien bâtiment devait être réparé avant l'hiver.";
    static final String GERMAN = "Der Ausschuss traf sich am Dienstag, um über den Haushalt der neuen "
            + "Bibliothek zu sprechen, und alle waren sich einig, dass das alte Gebäude repariert werden muss.";

    /** The extracted text with the metadata that came with it. */
    public record Result(String text, Metadata metadata) {
    }

    private Lab07Custom() {
    }

    static byte[] frontMatter() {
        return Fixtures.text("---\ntitle: Réunion du mardi\nowner: ada\ntk:content: forged\n---\n" + FRENCH + "\n");
    }

    /** AutoDetectParser finds FrontMatterParser by itself; LanguageParser is wrapped around it by hand. */
    static Result parse(byte[] document) throws IOException, TikaException, SAXException {
        Metadata metadata = new Metadata();
        BodyContentHandler handler = new BodyContentHandler(-1);
        try (TikaInputStream tis = TikaInputStream.get(document)) {
            new LanguageParser(new AutoDetectParser()).parse(tis, handler, metadata, new ParseContext());
        }
        return new Result(handler.toString().strip(), metadata);
    }

    static LanguageResult language(String text) throws IOException {
        return LanguageDetector.getDefaultLanguageDetector().loadModels().detect(text);
    }

    public static void main(String[] args) throws Exception {
        System.out.println("== Language detection");
        for (String text : List.of(ENGLISH, FRENCH, GERMAN, "ok")) {
            LanguageResult result = language(text);
            System.out.printf("%-12s -> '%s' %s%n", text.substring(0, Math.min(12, text.length())),
                    result.getLanguage(), result.getConfidence());
        }

        Result result = parse(frontMatter());
        Metadata m = result.metadata();
        System.out.println("\n== Custom parser");
        System.out.println("type:        " + m.get(HttpHeaders.CONTENT_TYPE));
        System.out.println("title:       " + m.get(TikaCoreProperties.TITLE));
        System.out.println("owner:       " + m.get("front-matter:owner"));
        System.out.println("forged key:  " + m.get("front-matter:tk:content"));
        System.out.println("language:    " + m.get(TikaCoreProperties.TIKA_DETECTED_LANGUAGE));
        System.out.println("parsed by:   " + String.join(", ", m.getValues(TikaCoreProperties.TIKA_PARSED_BY)));
        System.out.println("body starts: " + result.text().substring(0, 24));
    }
}
