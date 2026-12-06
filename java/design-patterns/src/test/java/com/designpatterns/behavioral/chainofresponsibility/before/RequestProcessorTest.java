package com.designpatterns.behavioral.chainofresponsibility.before;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class RequestProcessorTest {

    private final RequestProcessor processor = new RequestProcessor(Set.of("t1"));

    @Test
    void allChecksRunInOneHardCodedSequence() {
        assertEquals("401 Unauthorized", processor.process(new Request(null, "USER", "/home", "x")));
        assertEquals("403 Forbidden", processor.process(new Request("t1", "USER", "/admin", "x")));
        assertEquals("400 Bad Request", processor.process(new Request("t1", "USER", "/home", " ")));
        assertEquals("200 OK", processor.process(new Request("t1", "USER", "/home", "x")));
    }
}
