package com.designpatterns.behavioral.templatemethod.after;

import java.util.Arrays;
import java.util.List;

/**
 * AFTER: the template method {@link #generate(String)} fixes the algorithm's
 * skeleton once. Subclasses override only the step that differs.
 */
public abstract class DataReport {

    /** The template method: final, so the order of steps cannot be broken. */
    public final String generate(String raw) {
        List<Integer> values = parse(raw.strip());
        int total = values.stream().mapToInt(Integer::intValue).sum();
        return title() + ": " + values.size() + " values, total " + total;
    }

    /** Required step. */
    protected abstract List<Integer> parse(String data);

    /** Optional step (hook) with a default. */
    protected String title() {
        return "Report";
    }

    static List<Integer> parseNumbers(String commaSeparated) {
        return Arrays.stream(commaSeparated.split(",")).map(String::strip).map(Integer::parseInt).toList();
    }
}

class CsvReport extends DataReport {
    @Override
    protected List<Integer> parse(String data) {
        return parseNumbers(data);
    }
}

class JsonReport extends DataReport {
    @Override
    protected List<Integer> parse(String data) {
        return parseNumbers(data.substring(1, data.length() - 1));
    }

    @Override
    protected String title() {
        return "JSON Report";
    }
}
