package com.example.tikalabs.lab07;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import org.apache.tika.exception.TikaException;
import org.apache.tika.metadata.HttpHeaders;
import org.apache.tika.metadata.TikaCoreProperties;

import com.example.tikalabs.common.Fixtures;

class Lab07CustomTest {

    @Test
    void autoDetectParserFindsTheCustomParser() throws Exception {
        Lab07Custom.Result result = Lab07Custom.parse(Lab07Custom.frontMatter());
        assertEquals("text/x-front-matter", result.metadata().get(HttpHeaders.CONTENT_TYPE));
        assertEquals("Réunion du mardi", result.metadata().get(TikaCoreProperties.TITLE));
        assertEquals("ada", result.metadata().get("front-matter:owner"));
        assertEquals(Lab07Custom.FRENCH, result.text());
    }

    @Test
    void headerCannotForgeTikaKeys() throws Exception {
        Lab07Custom.Result result = Lab07Custom.parse(Lab07Custom.frontMatter());
        assertNull(result.metadata().get(TikaCoreProperties.TIKA_CONTENT));
        assertEquals("forged", result.metadata().get("front-matter:tk:content"));
    }

    @Test
    void handlesEmptyHeaderAndMissingFence() throws Exception {
        assertEquals("body", Lab07Custom.parse(Fixtures.text("---\n---\nbody")).text());
        assertThrows(TikaException.class, () -> Lab07Custom.parse(Fixtures.text("---\ntitle: never closed\n")));
    }

    @Test
    void languageIsRecordedWhileParsing() throws Exception {
        assertEquals("fra", Lab07Custom.parse(Lab07Custom.frontMatter()).metadata()
                .get(TikaCoreProperties.TIKA_DETECTED_LANGUAGE));
    }

    @Test
    void detectsLanguagesAndAdmitsDoubt() throws Exception {
        assertEquals("eng", Lab07Custom.language(Lab07Custom.ENGLISH).getLanguage());
        assertEquals("deu", Lab07Custom.language(Lab07Custom.GERMAN).getLanguage());
        assertTrue(Lab07Custom.language(Lab07Custom.ENGLISH).isReasonablyCertain());
        assertFalse(Lab07Custom.language("ok").isReasonablyCertain());
    }
}
