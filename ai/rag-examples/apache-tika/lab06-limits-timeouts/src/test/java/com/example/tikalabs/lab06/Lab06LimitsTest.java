package com.example.tikalabs.lab06;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import org.apache.tika.metadata.TikaCoreProperties;
import org.apache.tika.metadata.Zip;
import org.apache.tika.parser.ParseContext;
import org.apache.tika.pipes.api.PipesResult;

import com.example.tikalabs.common.Fixtures;

class Lab06LimitsTest {

    @Test
    void corruptContainerFailsButKeepsItsMetadata() throws Exception {
        Lab06Limits.Outcome outcome =
                Lab06Limits.parse(Fixtures.corruptPdf(), "broken.pdf", new ParseContext());
        assertNotNull(outcome.failure());
        assertNotNull(outcome.container().get(TikaCoreProperties.CONTAINER_EXCEPTION));
    }

    @Test
    void truncatedZipIsSalvagedWithoutAnException() throws Exception {
        Lab06Limits.Outcome outcome =
                Lab06Limits.parse(Fixtures.truncated(Fixtures.docx()), "report.docx", new ParseContext());
        assertNull(outcome.failure());
        assertEquals("true", outcome.container().get(Zip.SALVAGED));
    }

    @Test
    void corruptAttachmentDoesNotLoseItsSiblings() throws Exception {
        Lab06Limits.Outcome outcome =
                Lab06Limits.parse(Lab06Limits.zipWithOneCorruptEntry(), "mixed.zip", new ParseContext());
        assertNull(outcome.failure());
        assertTrue(outcome.documents().stream()
                .anyMatch(m -> m.get(TikaCoreProperties.EMBEDDED_EXCEPTION) != null));
        assertTrue(outcome.documents().stream()
                .map(m -> m.get(TikaCoreProperties.TIKA_CONTENT))
                .anyMatch(text -> text != null && text.contains("still here")));
    }

    @Test
    void zipBombIsStopped() throws Exception {
        Exception failure = Lab06Limits.parse(Fixtures.gzipBomb(5_000_000), "bomb.txt.gz",
                Lab06Limits.strictOutput()).failure();
        assertNotNull(failure);
        assertEquals("Zip bomb detected!", failure.getMessage());
    }

    @Test
    void depthAndCountLimitsFlagTheContainer() throws Exception {
        Lab06Limits.Outcome deep =
                Lab06Limits.parse(Fixtures.nestedZip(10), "deep.zip", Lab06Limits.embedded(3, -1));
        assertEquals(4, deep.documents().size());
        assertEquals("true", deep.container().get(TikaCoreProperties.EMBEDDED_DEPTH_LIMIT_REACHED));

        Lab06Limits.Outcome many =
                Lab06Limits.parse(Fixtures.nestedZip(10), "deep.zip", Lab06Limits.embedded(-1, 2));
        assertEquals(3, many.documents().size());
        assertEquals("true", many.container().get(TikaCoreProperties.EMBEDDED_RESOURCE_LIMIT_REACHED));
    }

    @Test
    void totalTimeoutSkipsTheRestAndKeepsWhatWasParsed() throws Exception {
        Lab06Limits.Outcome slow =
                Lab06Limits.parse(Lab06Limits.slowZip(400), "slow.zip", Lab06Limits.totalTimeout(1000));
        assertNull(slow.failure());
        assertEquals("true", slow.container().get(TikaCoreProperties.TASK_DEADLINE_REACHED));
        assertTrue(slow.documents().get(1).get(TikaCoreProperties.TIKA_CONTENT).contains("slept 400"));
        int parsed = slow.documents().size() - 1;
        assertTrue(parsed >= 1 && parsed < 4, "parsed " + parsed);
    }

    @Test
    void stalledForkIsKilled(@TempDir Path dir) throws Exception {
        PipesResult result = Lab06Limits.parseInFork(dir, 60_000, 30_000, 2_000);
        assertEquals(PipesResult.RESULT_STATUS.TIMEOUT, result.status(), result::toString);
    }
}
