package com.example.tikalabs.lab08;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import org.apache.tika.pipes.api.PipesResult;

import com.example.tikalabs.common.Fixtures;

class Lab08ServerPipesTest {

    private static LocalTikaServer server;
    private static TikaServerClient client;

    @BeforeAll
    static void startServer() throws Exception {
        server = new LocalTikaServer();
        client = new TikaServerClient(server.baseUri());
    }

    @AfterAll
    static void stopServer() throws Exception {
        if (server != null) {
            server.close();
        }
    }

    @Test
    void reportsItsVersionAndDetectsByContent() throws Exception {
        assertTrue(client.version().contains("4.3.0"));
        assertEquals("application/pdf", client.detect(Fixtures.pdf("x"), "notes.txt"));
    }

    @Test
    void returnsMarkdownAndText() throws Exception {
        assertTrue(client.content(Fixtures.html(), "md").contains("# Release plan"));
        assertFalse(client.content(Fixtures.html(), "text").contains("# Release plan"));
    }

    @Test
    void metaAndRmetaReturnJson() throws Exception {
        ObjectMapper json = new ObjectMapper();
        assertEquals("Quarterly Report",
                json.readTree(client.metadata(Fixtures.docx())).get("dc:title").asText());

        JsonNode docs = json.readTree(client.recursive(
                Fixtures.zip(Map.of("numbers.pdf", Fixtures.pdf("Net income: 1234")))));
        assertEquals(2, docs.size());
        assertTrue(docs.get(1).get("tk:content").asText().contains("Net income: 1234"));
    }

    @Test
    void pipesEmitsOneJsonFilePerInput(@TempDir Path dir) throws Exception {
        Lab08ServerPipes.writeInputs(dir.resolve("in"));
        Map<String, PipesResult> results = PipesIngest.run(dir.resolve("in"), dir.resolve("out"));
        assertEquals(PipesResult.RESULT_STATUS.EMIT_SUCCESS, results.get("report.docx").status(), results::toString);
        assertEquals(PipesResult.RESULT_STATUS.EMIT_SUCCESS_PARSE_EXCEPTION, results.get("broken.pdf").status());
        assertTrue(Files.readString(dir.resolve("out/numbers.pdf.json")).contains("Net income: 1234"));
    }
}
