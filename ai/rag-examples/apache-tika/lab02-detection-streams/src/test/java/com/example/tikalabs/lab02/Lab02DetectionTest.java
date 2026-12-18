package com.example.tikalabs.lab02;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.example.tikalabs.common.Fixtures;

class Lab02DetectionTest {

    private static final String DOCX =
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document";

    @Test
    void magicBytesBeatTheExtension() throws Exception {
        assertEquals("application/pdf", Lab02Detection.detect(Fixtures.pdf("x"), "notes.txt"));
        assertEquals("text/plain", Lab02Detection.detect(Fixtures.text("just words"), "invoice.pdf"));
    }

    @Test
    void theNameStillRefinesACompatibleType() throws Exception {
        assertEquals("text/csv", Lab02Detection.detect(Fixtures.text("a,b\n1,2\n"), "data.csv"));
    }

    @Test
    void containerDetectionLooksInsideTheZip() throws Exception {
        assertEquals(DOCX, Lab02Detection.detect(Fixtures.docx(), "archive.zip"));
    }

    @Test
    void spoofingIsAMismatchBetweenNameAndBytes() throws Exception {
        assertTrue(Lab02Detection.isSpoofed(Fixtures.text("just words"), "invoice.pdf"));
        assertFalse(Lab02Detection.isSpoofed(Fixtures.pdf("x"), "invoice.pdf"));
    }

    @Test
    void rewindNeedsEnableRewindBeforeTheFirstRead() throws Exception {
        byte[] pdf = Fixtures.pdf("x");
        assertTrue(Lab02Detection.readThenRewind(pdf, false).startsWith("IOException"));
        assertEquals("rewound, next byte is '%'", Lab02Detection.readThenRewind(pdf, true));
        assertTrue(Lab02Detection.enableRewindTooLate(pdf).startsWith("IOException"));
    }

    @Test
    void spooledTempFileIsDeletedOnClose() throws Exception {
        assertEquals("hasFile before=false, after=true, size=5, exists after close=false",
                Lab02Detection.spool(Fixtures.text("hello")));
    }
}
