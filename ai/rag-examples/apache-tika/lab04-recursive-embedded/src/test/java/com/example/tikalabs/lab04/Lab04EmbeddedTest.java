package com.example.tikalabs.lab04;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import org.apache.tika.metadata.HttpHeaders;
import org.apache.tika.metadata.Metadata;
import org.apache.tika.metadata.TikaCoreProperties;

import com.example.tikalabs.common.Fixtures;

class Lab04EmbeddedTest {

    @Test
    void recursiveParseYieldsOneRecordPerDocument() throws Exception {
        List<Metadata> docs = Lab04Embedded.recursive(Lab04Embedded.bundle());
        assertEquals("application/zip", docs.get(0).get(HttpHeaders.CONTENT_TYPE));

        Metadata pdf = docs.stream()
                .filter(m -> "application/pdf".equals(m.get(HttpHeaders.CONTENT_TYPE)))
                .findFirst().orElseThrow();
        assertEquals("/mail.eml/numbers.pdf", pdf.get(TikaCoreProperties.EMBEDDED_RESOURCE_PATH));
        assertEquals("2", pdf.get(TikaCoreProperties.EMBEDDED_DEPTH));
        assertTrue(pdf.get(TikaCoreProperties.TIKA_CONTENT).contains("Net income: 1234"));
    }

    @Test
    void extractorSeesNestedFilesAndSkipsExecutables() throws Exception {
        byte[] attachment = Fixtures.text("attached");
        byte[] zip = Fixtures.zip(Map.of("mail.eml", Fixtures.email("note.txt", attachment)));
        Map<String, byte[]> files = Lab04Embedded.collect(zip);
        assertArrayEquals(attachment, files.get("2:note.txt"), files.keySet()::toString);

        assertTrue(Lab04Embedded.collect(Lab04Embedded.bundle()).keySet().stream()
                .noneMatch(n -> n.endsWith(".exe")));
    }

    @Test
    void collectingDoesNotStopTheParserFromReading() throws Exception {
        // numbers.pdf is only reachable if mail.eml was still parsed after its bytes were copied.
        assertTrue(Lab04Embedded.collect(Lab04Embedded.bundle()).keySet().stream()
                .anyMatch(n -> n.endsWith(":numbers.pdf")));
    }
}
