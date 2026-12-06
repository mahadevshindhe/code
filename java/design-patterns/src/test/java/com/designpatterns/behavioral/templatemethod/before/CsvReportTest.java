package com.designpatterns.behavioral.templatemethod.before;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CsvReportTest {

    @Test
    void duplicatedAlgorithmsProduceTheSameShape() {
        assertEquals("Report: 3 values, total 6", new CsvReport().generate("1, 2, 3"));
        assertEquals("Report: 3 values, total 6", new JsonReport().generate("[1, 2, 3]"));
    }
}
