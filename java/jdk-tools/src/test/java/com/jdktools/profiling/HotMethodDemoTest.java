package com.jdktools.profiling;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class HotMethodDemoTest {

    @Test
    void fastVersionKeepsTheSameEmailsInTheSameOrder() {
        List<String> raw = HotMethodDemo.sampleEmails(2_000);
        assertEquals(HotMethodDemo.cleanSlow(raw), HotMethodDemo.cleanFast(raw));
    }

    @Test
    void dropsInvalidAndDuplicateEmails() {
        assertEquals(List.of("a@b.io"), HotMethodDemo.cleanFast(List.of("a@b.io", "bad", "a@b.io")));
    }
}
