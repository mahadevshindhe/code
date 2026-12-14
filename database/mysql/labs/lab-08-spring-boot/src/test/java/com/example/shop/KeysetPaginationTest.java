package com.example.shop;

import com.example.shop.query.OrderQueries;
import com.example.shop.query.OrderQueries.Cursor;
import com.example.shop.query.OrderQueries.OrderRow;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Topic 57: keyset pagination walks every row exactly once, even with ties and concurrent inserts. */
class KeysetPaginationTest extends AbstractMySqlIT {

    static final int ORDERS = 95, PAGE = 10;

    @Autowired OrderQueries queries;
    long customerId;
    final Instant base = Instant.parse("2026-11-01T00:00:00Z");

    @BeforeEach
    void seed() {
        customerId = newCustomer("pager@example.com").getId();
        // only 10 distinct timestamps for 95 rows: the id tie-breaker is essential
        jdbc.batchUpdate("INSERT INTO orders (customer_id, status, total, created_at) VALUES (?, 'NEW', ?, ?)",
                java.util.stream.IntStream.range(0, ORDERS).mapToObj(i -> new Object[]{
                        customerId, i, Timestamp.from(base.plusSeconds(60L * (i % 10)))}).toList());
    }

    List<Long> expectedOrder() {
        return jdbc.queryForList("SELECT id FROM orders WHERE customer_id = ? ORDER BY created_at DESC, id DESC",
                Long.class, customerId);
    }

    @Test
    void keysetWalkReturnsEveryRowOnceInOrder() {
        List<Long> seen = new ArrayList<>();
        Cursor cursor = null;
        List<OrderRow> page;
        do {
            page = queries.keysetPage(customerId, cursor, PAGE);
            page.forEach(r -> seen.add(r.id()));
            if (!page.isEmpty()) cursor = Cursor.after(page.getLast());
        } while (page.size() == PAGE);
        assertThat(seen).containsExactlyElementsOf(expectedOrder());
    }

    @Test
    void offsetPagesShiftWhenRowsAreInsertedButKeysetPagesDoNot() {
        List<OrderRow> offsetPage0 = queries.offsetPage(customerId, 0, PAGE);
        List<OrderRow> keysetPage0 = queries.keysetPage(customerId, null, PAGE);

        // a new order arrives while the user is reading page 0
        jdbc.update("INSERT INTO orders (customer_id, status, total, created_at) VALUES (?, 'NEW', 1, ?)",
                customerId, Timestamp.from(base.plusSeconds(3600)));

        List<OrderRow> offsetPage1 = queries.offsetPage(customerId, 1, PAGE);
        List<OrderRow> keysetPage1 = queries.keysetPage(customerId, Cursor.after(keysetPage0.getLast()), PAGE);

        assertThat(offsetPage1.getFirst().id()).isEqualTo(offsetPage0.getLast().id());   // duplicate row shown again
        assertThat(keysetPage1).extracting(OrderRow::id).doesNotContainAnyElementsOf(
                keysetPage0.stream().map(OrderRow::id).toList());                       // no duplicates
    }
}
