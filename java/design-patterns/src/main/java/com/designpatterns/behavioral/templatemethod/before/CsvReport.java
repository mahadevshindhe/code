package com.designpatterns.behavioral.templatemethod.before;

import java.util.Arrays;
import java.util.List;

/**
 * BEFORE: CSV and JSON reports repeat the same algorithm (clean, parse,
 * analyse, format). Only parsing differs, yet a fix to any shared step must
 * be copied into every class.
 */
public class CsvReport {

    public String generate(String raw) {
        String data = raw.strip();                                             // duplicated
        List<Integer> values = Arrays.stream(data.split(","))
                .map(String::strip).map(Integer::parseInt).toList();           // specific
        int total = values.stream().mapToInt(Integer::intValue).sum();          // duplicated
        return "Report: " + values.size() + " values, total " + total;          // duplicated
    }
}

class JsonReport {

    public String generate(String raw) {
        String data = raw.strip();                                             // duplicated
        String inner = data.substring(1, data.length() - 1);                    // specific
        List<Integer> values = Arrays.stream(inner.split(","))
                .map(String::strip).map(Integer::parseInt).toList();           // specific
        int total = values.stream().mapToInt(Integer::intValue).sum();          // duplicated
        return "Report: " + values.size() + " values, total " + total;          // duplicated
    }
}
