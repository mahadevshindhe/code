package com.sysdesign.warehouse;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Dictionary plus run-length encoding for one column: each distinct value is stored once, and repeated
 * neighbours are stored as (code, count). Sorted, low-cardinality columns shrink to almost nothing.
 */
final class RunLengthColumn {

    private record Run(int code, int count) {
    }

    private final List<String> dictionary;
    private final List<Run> runs = new ArrayList<>();

    RunLengthColumn(List<String> values) {
        Map<String, Integer> codes = new LinkedHashMap<>();
        for (String value : values) {
            codes.putIfAbsent(value, codes.size());
            int code = codes.get(value);
            if (!runs.isEmpty() && runs.getLast().code() == code) {
                runs.set(runs.size() - 1, new Run(code, runs.getLast().count() + 1));
            } else {
                runs.add(new Run(code, 1));
            }
        }
        dictionary = List.copyOf(codes.keySet());
    }

    List<String> decode() {
        List<String> out = new ArrayList<>();
        for (Run run : runs) {
            for (int i = 0; i < run.count(); i++) {
                out.add(dictionary.get(run.code()));
            }
        }
        return out;
    }

    /** shortcut: 8 bytes per run; Parquet bit-packs codes and counts into far less. */
    int bytes() {
        return dictionary.stream().mapToInt(String::length).sum() + 8 * runs.size();
    }
}
