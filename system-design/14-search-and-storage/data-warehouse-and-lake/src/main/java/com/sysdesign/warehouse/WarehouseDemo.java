package com.sysdesign.warehouse;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

/** Runs every warehouse and lake scenario in order. */
public class WarehouseDemo {

    private static final LocalDate DEC_1 = LocalDate.of(2026, 12, 1);

    public static void main(String[] args) {
        rowVersusColumn();
        dataLayout();
        slowlyChangingDimension();
        partitionPruning();
        snapshotsAndConflicts();
    }

    /** 1,000 sales per day, sorted by day and region. */
    static List<Sale> sales(int days) {
        Random random = new Random(42);
        String[] regions = {"APAC", "EMEA", "LATAM", "NA"};
        List<Sale> rows = new ArrayList<>();
        for (int d = 0; d < days; d++) {
            for (int i = 0; i < 1_000; i++) {
                rows.add(new Sale(DEC_1.plusDays(d), "customer-" + random.nextInt(10_000), regions[random.nextInt(4)],
                        "product-" + random.nextInt(500), 100 + random.nextInt(10_000)));
            }
        }
        rows.sort(Comparator.comparing(Sale::day).thenComparing(Sale::region));
        return rows;
    }

    static void rowVersusColumn() {
        header("1. Revenue by region over 30,000 rows: bytes read by a row store and a column store");
        List<Sale> rows = sales(30);
        long rowBytes = rows.stream().mapToLong(Sale::rowBytes).sum();
        var file = new ColumnarFile(rows, 1_000);
        var month = file.revenueByRegion(DEC_1, DEC_1.plusDays(29));
        var day = file.revenueByRegion(DEC_1.plusDays(9), DEC_1.plusDays(9));
        System.out.printf("row store, full scan:        %,9d bytes%n", rowBytes);
        System.out.printf("column store, whole month:   %,9d bytes (3 of 5 columns)%n", month.bytesRead());
        System.out.printf("column store, one day:       %,9d bytes (%d row group read, %d skipped)%n",
                day.bytesRead(), day.groupsRead(), day.groupsSkipped());
    }

    static void dataLayout() {
        header("2. Layout decides cost: the same one-day query on sorted and shuffled data");
        List<Sale> rows = sales(30);
        LocalDate day = DEC_1.plusDays(9);
        var sorted = new ColumnarFile(rows, 1_000).revenueByRegion(day, day);
        Collections.shuffle(rows, new Random(7));
        var shuffled = new ColumnarFile(rows, 1_000).revenueByRegion(day, day);
        System.out.printf("sorted by day: %2d groups read, %,9d bytes%n", sorted.groupsRead(), sorted.bytesRead());
        System.out.printf("shuffled:      %2d groups read, %,9d bytes%n", shuffled.groupsRead(), shuffled.bytesRead());
        System.out.println("same answer:   " + sorted.revenueByRegion().equals(shuffled.revenueByRegion()));
    }

    static void slowlyChangingDimension() {
        header("3. Slowly changing dimension type 2: Ann moves from EMEA to NA on 15 December");
        CustomerDimension customers = new CustomerDimension();
        customers.upsert("ann", "EMEA", DEC_1);
        customers.upsert("ann", "NA", DEC_1.plusDays(14));
        customers.history("ann").forEach(System.out::println);
        for (LocalDate day : List.of(DEC_1.plusDays(9), DEC_1.plusDays(19))) {
            System.out.println("sale on " + day + " counts for " + customers.asOf("ann", day).orElseThrow().region());
        }
    }

    static void partitionPruning() {
        header("4. Partition pruning and compaction: 30 days, 10 small files per day");
        LakeTable table = new LakeTable();
        List<Sale> rows = sales(30);
        for (int batch = 0; batch < 10; batch++) {
            List<Sale> part = new ArrayList<>();
            for (int i = batch; i < rows.size(); i += 10) {
                part.add(rows.get(i));
            }
            table.append(part);
        }
        LocalDate day = DEC_1.plusDays(9);
        printScan("before compaction", table.scan(table.current().id(), day, day));
        table.compact(table.current(), day);
        printScan("after compaction ", table.scan(table.current().id(), day, day));
    }

    static void snapshotsAndConflicts() {
        header("5. Snapshots: time travel and optimistic commits");
        LakeTable table = new LakeTable();
        table.append(List.of(new Sale(DEC_1, "ann", "EMEA", "shoes", 5_000)));
        LakeTable.Snapshot base = table.current();
        table.append(List.of(new Sale(DEC_1, "bob", "NA", "socks", 900)));
        System.out.println("rows now:           " + table.scan(table.current().id(), DEC_1, DEC_1).rows().size());
        System.out.println("rows at snapshot " + base.id() + ": " + table.scan(base.id(), DEC_1, DEC_1).rows().size());
        try {
            table.compact(base, DEC_1);
        } catch (IllegalStateException e) {
            System.out.println("stale compaction:   " + e.getMessage());
        }
    }

    private static void printScan(String label, LakeTable.Scan scan) {
        System.out.println(label + ": " + scan.filesRead() + " files read, " + scan.filesSkipped() + " skipped, "
                + scan.rows().size() + " rows");
    }

    private static void header(String title) {
        System.out.println();
        System.out.println("=== " + title);
    }
}
