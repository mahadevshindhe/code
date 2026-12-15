package com.sysdesign.jpa;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.SQLTransientConnectionException;

/**
 * What a too-small pool looks like: with every connection checked out, the next caller waits
 * {@code connectionTimeout} and then fails. In an application this shows up as latency, then
 * "Connection is not available, request timed out after ...ms".
 */
public final class PoolExhaustion {

    private PoolExhaustion() {
    }

    /** Returns how long the extra caller waited before failing, in ms. */
    public static long waitOfOneTooMany(int poolSize, long connectionTimeoutMs) throws SQLException {
        HikariConfig hc = new HikariConfig();
        hc.setJdbcUrl("jdbc:h2:mem:pool;DB_CLOSE_DELAY=-1");
        hc.setUsername("sa");
        hc.setMaximumPoolSize(poolSize);
        hc.setConnectionTimeout(connectionTimeoutMs); // Hikari's minimum is 250 ms
        try (HikariDataSource ds = new HikariDataSource(hc)) {
            Connection[] held = new Connection[poolSize];
            for (int i = 0; i < poolSize; i++) {
                held[i] = ds.getConnection(); // e.g. requests stuck in slow transactions
            }
            long start = System.nanoTime();
            try (Connection ignored = ds.getConnection()) {
                throw new IllegalStateException("expected the pool to be exhausted");
            } catch (SQLTransientConnectionException expected) {
                return (System.nanoTime() - start) / 1_000_000;
            } finally {
                for (Connection c : held) {
                    c.close();
                }
            }
        }
    }

    /**
     * Little's law sizing: connections busy = queries per second x time each query holds a connection.
     * Add headroom, and keep the total across all instances below the database's limit.
     */
    public static int connectionsNeeded(double queriesPerSecond, double millisHeldPerQuery, double headroom) {
        return (int) Math.ceil(queriesPerSecond * millisHeldPerQuery * headroom / 1000.0);
    }
}
