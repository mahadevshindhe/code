package com.sysdesign.warehouse;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.*;

class WarehouseTest {

    private static final LocalDate D1 = LocalDate.of(2026, 12, 1);
    private static final LocalDate D2 = D1.plusDays(1);
    private static final LocalDate D3 = D1.plusDays(2);

    private static Sale sale(LocalDate day, String region, long cents) {
        return new Sale(day, "c", region, "p", cents);
    }

    @Test
    void encodingRoundTripsAndShrinksSortedColumns() {
        List<String> values = List.of("a", "a", "b", "a", "c", "c", "c");
        assertEquals(values, new RunLengthColumn(values).decode());
        List<String> sorted = values.stream().sorted().toList();
        assertTrue(new RunLengthColumn(sorted).bytes() < new RunLengthColumn(values).bytes());
        assertEquals(List.of(), new RunLengthColumn(List.of()).decode());
    }

    @Test
    void columnarQueryMatchesARowByRowScanWhateverTheLayout() {
        List<Sale> rows = WarehouseDemo.sales(5);
        Map<String, Long> expected = new TreeMap<>();
        rows.stream().filter(s -> s.day().equals(D2) || s.day().equals(D3))
                .forEach(s -> expected.merge(s.region(), s.cents(), Long::sum));
        assertEquals(expected, new ColumnarFile(rows, 300).revenueByRegion(D2, D3).revenueByRegion());
        Collections.shuffle(rows, new Random(1));
        assertEquals(expected, new ColumnarFile(rows, 300).revenueByRegion(D2, D3).revenueByRegion());
    }

    @Test
    void statisticsSkipRowGroupsOutsideTheRange() {
        var file = new ColumnarFile(WarehouseDemo.sales(5), 1_000);
        var result = file.revenueByRegion(D2, D2);
        assertEquals(1, result.groupsRead());
        assertEquals(4, result.groupsSkipped());
        assertEquals(0, file.revenueByRegion(D1.minusDays(9), D1.minusDays(1)).bytesRead());
    }

    @Test
    void dimensionKeepsHistoryWithHalfOpenIntervals() {
        CustomerDimension dim = new CustomerDimension();
        dim.upsert("ann", "EMEA", D1);
        dim.upsert("ann", "EMEA", D2); // unchanged: no new row
        dim.upsert("ann", "NA", D3);
        assertEquals(2, dim.history("ann").size());
        assertEquals("EMEA", dim.asOf("ann", D2).orElseThrow().region());
        assertEquals("NA", dim.asOf("ann", D3).orElseThrow().region());
        assertTrue(dim.asOf("ann", D1.minusDays(1)).isEmpty());
        assertTrue(dim.asOf("bob", D1).isEmpty());
        assertThrows(IllegalArgumentException.class, () -> dim.upsert("ann", "APAC", D2));
    }

    @Test
    void scanOpensOnlyMatchingPartitions() {
        LakeTable table = new LakeTable();
        table.append(List.of(sale(D1, "NA", 1), sale(D2, "NA", 2), sale(D3, "NA", 3)));
        var scan = table.scan(table.current().id(), D2, D3);
        assertEquals(2, scan.filesRead());
        assertEquals(1, scan.filesSkipped());
        assertEquals(List.of(2L, 3L), scan.rows().stream().map(Sale::cents).toList());
    }

    @Test
    void compactionKeepsRowsAndOldSnapshotsReadable() {
        LakeTable table = new LakeTable();
        table.append(List.of(sale(D1, "NA", 1)));
        var before = table.append(List.of(sale(D1, "NA", 2), sale(D2, "NA", 3)));
        var after = table.compact(before, D1);
        assertEquals(3, before.files().size());
        assertEquals(2, after.files().size());
        assertEquals(List.of(1L, 2L), table.scan(after.id(), D1, D1).rows().stream().map(Sale::cents).toList());
        assertEquals(2, table.scan(before.id(), D1, D1).filesRead());
        assertEquals(1, table.scan(1, D1, D2).rows().size(), "time travel to the first append");
    }

    @Test
    void staleCommitIsRejectedAndLeavesTheTableUnchanged() {
        LakeTable table = new LakeTable();
        var base = table.append(List.of(sale(D1, "NA", 1)));
        var current = table.append(List.of(sale(D1, "NA", 2)));
        assertThrows(IllegalStateException.class, () -> table.compact(base, D1));
        assertEquals(current, table.current());
        assertDoesNotThrow(() -> table.compact(table.current(), D1));
    }
}
