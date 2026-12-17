package com.sysdesign.outbox;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

/** An in-memory H2 database with the service's tables, the outbox table and a consumer's inbox table. */
public final class Database {

    private final String url;

    public Database(String name) {
        this.url = "jdbc:h2:mem:" + name + ";DB_CLOSE_DELAY=-1";
        try (Connection c = connect(); Statement s = c.createStatement()) {
            s.execute("""
                    CREATE TABLE orders (
                        id       VARCHAR(36) PRIMARY KEY,
                        customer VARCHAR(100) NOT NULL,
                        total    DECIMAL(12, 2) NOT NULL)""");
            s.execute("""
                    CREATE TABLE outbox (
                        id             BIGINT AUTO_INCREMENT PRIMARY KEY,
                        event_id       VARCHAR(36) NOT NULL UNIQUE,
                        aggregate_type VARCHAR(50) NOT NULL,
                        aggregate_id   VARCHAR(36) NOT NULL,
                        event_type     VARCHAR(50) NOT NULL,
                        payload        VARCHAR(4000) NOT NULL,
                        created_at     TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL,
                        published_at   TIMESTAMP)""");
            s.execute("CREATE INDEX outbox_unpublished ON outbox (published_at, id)");
            // inbox / processed-messages table on the consumer side
            s.execute("CREATE TABLE processed_events (event_id VARCHAR(36) PRIMARY KEY)");
            s.execute("CREATE TABLE shipments (order_id VARCHAR(36) NOT NULL)");
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    public Connection connect() throws SQLException {
        return DriverManager.getConnection(url, "sa", "");
    }

    public long count(String sql) throws SQLException {
        try (Connection c = connect(); var rs = c.createStatement().executeQuery(sql)) {
            rs.next();
            return rs.getLong(1);
        }
    }
}
