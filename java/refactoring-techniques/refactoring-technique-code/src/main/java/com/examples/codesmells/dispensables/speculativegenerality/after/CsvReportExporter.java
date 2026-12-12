package com.examples.codesmells.dispensables.speculativegenerality.after;

import java.util.List;

/**
 * Fix: Collapse Hierarchy (drop the abstract base and the interface), Inline Class (drop the factory)
 * and Remove Parameter (drop the unused options). Add the abstraction back when a second format
 * actually arrives.
 */
public class CsvReportExporter {
    public String export(List<String> rows) {
        return String.join("\n", rows);
    }
}
