package com.sysdesign.warehouse;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * An Iceberg/Delta-style table: immutable data files plus a list of snapshots, each naming the files that
 * make up the table. A commit publishes a new snapshot in one step, so readers never see half a write.
 */
public final class LakeTable {

    /** An immutable file holding the rows of one partition (here: one day). */
    public record DataFile(String path, LocalDate day, List<Sale> rows) {
    }

    public record Snapshot(long id, List<DataFile> files) {
    }

    public record Scan(List<Sale> rows, int filesRead, int filesSkipped) {
    }

    private final List<Snapshot> snapshots = new ArrayList<>(List.of(new Snapshot(0, List.of())));
    private int nextFile = 1;

    public synchronized Snapshot current() {
        return snapshots.getLast();
    }

    /** Writes one file per day, then commits. Appends conflict with nothing, so they use the latest base. */
    public synchronized Snapshot append(List<Sale> rows) {
        return commit(current(), List.of(), write(rows));
    }

    /**
     * Merges the small files of one day, as seen in {@code base}, into one. The rows are unchanged.
     *
     * @throws IllegalStateException if another commit happened since {@code base}: re-read and retry
     */
    public synchronized Snapshot compact(Snapshot base, LocalDate day) {
        List<DataFile> small = base.files().stream().filter(f -> f.day().equals(day)).toList();
        return commit(base, small, write(small.stream().flatMap(f -> f.rows().stream()).toList()));
    }

    /** Reads a snapshot, opening only files whose partition can match. Any retained snapshot works: time travel. */
    public synchronized Scan scan(long snapshotId, LocalDate from, LocalDate to) {
        List<DataFile> files = snapshots.stream().filter(s -> s.id() == snapshotId).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("no snapshot " + snapshotId)).files();
        List<DataFile> matching = files.stream()
                .filter(f -> !f.day().isBefore(from) && !f.day().isAfter(to))
                .toList();
        List<Sale> rows = matching.stream().flatMap(f -> f.rows().stream()).toList();
        return new Scan(rows, matching.size(), files.size() - matching.size());
    }

    /**
     * Optimistic concurrency: the swap succeeds only if nobody committed since {@code base}.
     * shortcut: any change is a conflict; Iceberg retries when the changed files do not overlap.
     */
    private Snapshot commit(Snapshot base, List<DataFile> removed, List<DataFile> added) {
        if (base.id() != current().id()) {
            throw new IllegalStateException("commit conflict: based on snapshot " + base.id() + ", current is " + current().id());
        }
        List<DataFile> files = new ArrayList<>(base.files());
        files.removeAll(removed);
        files.addAll(added);
        Snapshot next = new Snapshot(base.id() + 1, List.copyOf(files));
        snapshots.add(next);
        return next;
    }

    private List<DataFile> write(List<Sale> rows) {
        Map<LocalDate, List<Sale>> byDay = rows.stream()
                .collect(Collectors.groupingBy(Sale::day, TreeMap::new, Collectors.toList()));
        List<DataFile> files = new ArrayList<>();
        byDay.forEach((day, dayRows) ->
                files.add(new DataFile("day=" + day + "/part-" + nextFile++ + ".parquet", day, List.copyOf(dayRows))));
        return files;
    }
}
