package com.example.tikalabs.lab05;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import org.apache.tika.config.EmbeddedLimits;
import org.apache.tika.config.TimeoutLimits;
import org.apache.tika.config.loader.TikaLoader;
import org.apache.tika.parser.ParseContext;

import com.example.tikalabs.common.Fixtures;

class Lab05ConfigTest {

    @Test
    void parseContextSectionBecomesTypedObjects() throws Exception {
        ParseContext context = Lab05Config.loader().loadParseContext();
        assertEquals(2, context.get(EmbeddedLimits.class).getMaxDepth());
        assertEquals(60_000, context.get(TimeoutLimits.class).getTotalTaskTimeoutMillis());
    }

    @Test
    void requestConfigOverridesTheFile() throws Exception {
        TikaLoader loader = Lab05Config.loader();
        byte[] pdf = Fixtures.pdf("one", "two", "three");
        assertEquals("one", Lab05Config.parse(loader, pdf, loader.loadParseContext()));
        assertEquals("one two", Lab05Config.parse(loader, pdf, Lab05Config.withConfigObject(loader, 2)));
        assertEquals("one two three",
                Lab05Config.parse(loader, pdf, Lab05Config.withJson(loader, "{\"maxPages\": -1}")));
    }

    @Test
    void jsonOverrideKeepsTheOtherConfiguredValues() throws Exception {
        TikaLoader loader = Lab05Config.loader();
        ParseContext context = Lab05Config.withJson(loader, "{\"sortByPosition\": true}");
        assertEquals("one", Lab05Config.parse(loader, Fixtures.pdf("one", "two"), context));
    }

    @Test
    void unknownTopLevelKeyIsRejected() throws Exception {
        assertTrue(Lab05Config.loadError("{\"parser\": []}").contains("Unknown configuration key"));
    }
}
