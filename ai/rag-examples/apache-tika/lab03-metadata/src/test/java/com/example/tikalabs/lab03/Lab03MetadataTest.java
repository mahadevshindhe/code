package com.example.tikalabs.lab03;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

import org.apache.tika.metadata.Metadata;
import org.apache.tika.metadata.TikaCoreProperties;
import org.apache.tika.parser.ParseContext;

import com.example.tikalabs.common.Fixtures;

class Lab03MetadataTest {

    @Test
    void readsTypedProperties() throws Exception {
        Metadata m = Lab03Metadata.extract(Fixtures.docx(), new ParseContext());
        assertEquals("Quarterly Report", m.get(TikaCoreProperties.TITLE));
        assertEquals("Ada Lovelace", m.get(TikaCoreProperties.CREATOR));
        assertEquals("2026-01-15T10:00:00Z", m.getDate(TikaCoreProperties.CREATED).toInstant().toString());
    }

    @Test
    void tikaWritesTkKeysAndNeverLegacyOnes() throws Exception {
        Metadata m = Lab03Metadata.extract(Fixtures.docx(), new ParseContext());
        assertNotNull(m.get("tk:parsed-by"));
        assertTrue(Arrays.stream(m.names()).noneMatch(n -> n.startsWith("X-TIKA:")));
    }

    @Test
    void stringWritesCannotForgeReservedKeys() {
        assertTrue(Lab03Metadata.tryStringWrite("tk:content").startsWith("rejected"));
        assertTrue(Lab03Metadata.tryStringWrite("X-TIKA:content").startsWith("rejected"));
        assertEquals("accepted", Lab03Metadata.tryStringWrite("my-app:owner"));
    }

    @Test
    void keyPrefixNamespacesHostileNames() {
        Metadata m = new Metadata();
        m.add(Lab03Metadata.CRM, "tk:content", "x");
        assertEquals("x", m.get("crm:tk:content"));
        assertEquals(1, m.size());
    }

    @Test
    void limiterTruncatesAndSaysSo() throws Exception {
        Metadata m = Lab03Metadata.extract(Fixtures.docx(), Lab03Metadata.limitValuesTo(10));
        String title = m.get(TikaCoreProperties.TITLE);
        assertTrue("Quarterly Report".startsWith(title) && title.length() < "Quarterly Report".length(), title);
        assertEquals("true", m.get(TikaCoreProperties.TRUNCATED_METADATA));
    }
}
