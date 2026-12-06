package com.designpatterns.behavioral.templatemethod.after;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DataReportTest {

    @Test
    void subclassesOnlyProvideTheParsingStep() {
        assertEquals("Report: 3 values, total 6", new CsvReport().generate(" 1, 2, 3 "));
    }

    @Test
    void hookCustomisesOptionalStep() {
        assertEquals("JSON Report: 3 values, total 6", new JsonReport().generate("[1, 2, 3]"));
    }
}
