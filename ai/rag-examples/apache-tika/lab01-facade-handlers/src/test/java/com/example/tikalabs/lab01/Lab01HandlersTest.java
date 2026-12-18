package com.example.tikalabs.lab01;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import org.apache.tika.sax.BasicContentHandlerFactory.HANDLER_TYPE;

import com.example.tikalabs.common.Fixtures;

class Lab01HandlersTest {

    @Test
    void facadeReturnsPlainText() throws Exception {
        String text = Lab01Handlers.facade(Fixtures.html());
        assertTrue(text.contains("Release plan"));
        assertFalse(text.contains("# Release plan"));
        assertFalse(text.contains("<h1>"));
    }

    @Test
    void defaultHandlerIsMarkdown() throws Exception {
        String markdown = Lab01Handlers.renderDefault(Fixtures.html());
        assertTrue(markdown.contains("# Release plan"), markdown);
        assertEquals(Lab01Handlers.render(Fixtures.html(), HANDLER_TYPE.MARKDOWN), markdown);
    }

    @Test
    void xmlHandlerKeepsTheHeadThatBodyDrops() throws Exception {
        assertTrue(Lab01Handlers.render(Fixtures.html(), HANDLER_TYPE.XML).contains("<title>Tika Field Notes</title>"));
        assertFalse(Lab01Handlers.render(Fixtures.html(), HANDLER_TYPE.BODY).contains("Tika Field Notes"));
    }

    @Test
    void wordHeadingBecomesMarkdownHeading() throws Exception {
        assertTrue(Lab01Handlers.render(Fixtures.docx(), HANDLER_TYPE.MARKDOWN).contains("# Summary"));
    }

    @Test
    void onlyBodyContentHandlerReportsTruncation() throws Exception {
        byte[] text = Fixtures.text("0123456789".repeat(5));
        assertEquals("012345678901", Lab01Handlers.facade(text, 12));
        assertEquals(new Lab01Handlers.Limited("012345678901", true), Lab01Handlers.bodyWithLimit(text, 12));
        assertFalse(Lab01Handlers.bodyWithLimit(text, 1000).truncated());
    }
}
