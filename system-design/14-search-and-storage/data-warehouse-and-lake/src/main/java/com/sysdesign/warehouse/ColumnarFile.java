package com.sysdesign.warehouse;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * A Parquet-style file: rows are cut into row groups, and inside a group each column is stored on its own
 * with min/max statistics. A query reads only the columns it names, and only groups that can match.
 */
public final class ColumnarFile {

    public record QueryResult(Map<String, Long> revenueByRegion, int groupsRead, int groupsSkipped, long bytesRead) {
    }

    private record RowGroup(LocalDate minDay, LocalDate maxDay, List<LocalDate> days, RunLengthColumn region, long[] cents) {
    }

    // shortcut: only the columns the demo query needs are kept; a real file stores all of them.
    private final List<RowGroup> groups = new ArrayList<>();

    public ColumnarFile(List<Sale> rows, int rowsPerGroup) {
        for (int i = 0; i < rows.size(); i += rowsPerGroup) {
            List<Sale> g = rows.subList(i, Math.min(i + rowsPerGroup, rows.size()));
            List<LocalDate> days = g.stream().map(Sale::day).toList();
            groups.add(new RowGroup(
                    days.stream().min(LocalDate::compareTo).orElseThrow(),
                    days.stream().max(LocalDate::compareTo).orElseThrow(),
                    days,
                    new RunLengthColumn(g.stream().map(Sale::region).toList()),
                    g.stream().mapToLong(Sale::cents).toArray()));
        }
    }

    /** SELECT region, SUM(cents) WHERE day BETWEEN from AND to GROUP BY region. */
    public QueryResult revenueByRegion(LocalDate from, LocalDate to) {
        Map<String, Long> revenue = new TreeMap<>();
        int read = 0;
        long bytes = 0;
        for (RowGroup g : groups) {
            if (g.maxDay().isBefore(from) || g.minDay().isAfter(to)) {
                continue; // the statistics prove that no row can match: not one byte of data is read
            }
            read++;
            bytes += 4L * g.days().size() + g.region().bytes() + 8L * g.cents().length;
            List<String> regions = g.region().decode();
            for (int r = 0; r < g.cents().length; r++) {
                LocalDate day = g.days().get(r);
                if (!day.isBefore(from) && !day.isAfter(to)) {
                    revenue.merge(regions.get(r), g.cents()[r], Long::sum);
                }
            }
        }
        return new QueryResult(revenue, read, groups.size() - read, bytes);
    }
}
