package com.example.shop.query;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;

/** Read-side queries with JdbcClient (topic 90): offset vs keyset pagination (topic 57). */
@Repository
public class OrderQueries {
    public record OrderRow(long id, Instant createdAt, BigDecimal total) {}

    /** The keyset cursor = sort key of the last row of the previous page. Encode it opaquely in an API. */
    public record Cursor(Instant createdAt, long id) {
        public static Cursor after(OrderRow row) { return new Cursor(row.createdAt(), row.id()); }
    }

    private static final RowMapper<OrderRow> ROW = (rs, i) ->
            new OrderRow(rs.getLong("id"), rs.getTimestamp("created_at").toInstant(), rs.getBigDecimal("total"));

    private final JdbcClient jdbc;

    public OrderQueries(JdbcClient jdbc) { this.jdbc = jdbc; }

    public List<OrderRow> offsetPage(long customerId, int page, int size) {
        return jdbc.sql("""
                        SELECT id, created_at, total FROM orders WHERE customer_id = ?
                        ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?""")
                .params(customerId, size, page * size).query(ROW).list();
    }

    /**
     * Keyset page. The predicate is written out with OR, not as (created_at, id) < (?, ?):
     * MySQL does not use an index range for row-constructor inequalities (lab 05, exercise 5.5).
     * id breaks ties between rows with the same created_at.
     */
    public List<OrderRow> keysetPage(long customerId, Cursor after, int size) {
        if (after == null) {
            return jdbc.sql("""
                            SELECT id, created_at, total FROM orders WHERE customer_id = ?
                            ORDER BY created_at DESC, id DESC LIMIT ?""")
                    .params(customerId, size).query(ROW).list();
        }
        Timestamp ts = Timestamp.from(after.createdAt());
        return jdbc.sql("""
                        SELECT id, created_at, total FROM orders
                        WHERE customer_id = ? AND (created_at < ? OR (created_at = ? AND id < ?))
                        ORDER BY created_at DESC, id DESC LIMIT ?""")
                .params(customerId, ts, ts, after.id(), size).query(ROW).list();
    }
}
