package com.sysdesign.tx;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Real JDBC against an in-memory H2 database (default isolation READ COMMITTED), showing the lost
 * update and the three standard fixes: an atomic UPDATE, optimistic locking with a version column,
 * and pessimistic locking with SELECT ... FOR UPDATE.
 */
public final class Bank {

    private final String url;

    public final AtomicLong optimisticRetries = new AtomicLong();

    public Bank(String dbName, long openingBalance) throws SQLException {
        url = "jdbc:h2:mem:" + dbName + ";DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=10000";
        try (Connection c = DriverManager.getConnection(url, "sa", ""); Statement s = c.createStatement()) {
            s.execute("DROP TABLE IF EXISTS account");
            s.execute("CREATE TABLE account (id INT PRIMARY KEY, balance BIGINT NOT NULL, version BIGINT NOT NULL DEFAULT 0)");
            s.execute("INSERT INTO account (id, balance) VALUES (1, " + openingBalance + ")");
        }
    }

    /** A connection with autocommit off: the caller owns the transaction. */
    public Connection connect() throws SQLException {
        Connection c = DriverManager.getConnection(url, "sa", "");
        c.setAutoCommit(false);
        return c;
    }

    public long balance() throws SQLException {
        try (Connection c = connect()) {
            long b = read(c, "SELECT balance FROM account WHERE id = 1");
            c.commit();
            return b;
        }
    }

    /** Read, add in Java, write back: two of these interleaved lose one deposit. */
    public void naiveDeposit(long amount) throws SQLException {
        try (Connection c = connect()) {
            long b = read(c, "SELECT balance FROM account WHERE id = 1");
            write(c, b + amount);
            c.commit();
        }
    }

    /** Let the database do the arithmetic: the row lock taken by UPDATE serializes the increments. */
    public void atomicDeposit(long amount) throws SQLException {
        try (Connection c = connect(); PreparedStatement ps = c.prepareStatement("UPDATE account SET balance = balance + ? WHERE id = 1")) {
            ps.setLong(1, amount);
            ps.executeUpdate();
            c.commit();
        }
    }

    /** Compare-and-set on a version column; 0 rows updated means someone else won, so re-read and retry. */
    public void optimisticDeposit(long amount) throws SQLException {
        while (true) {
            try (Connection c = connect();
                 PreparedStatement read = c.prepareStatement("SELECT balance, version FROM account WHERE id = 1");
                 PreparedStatement cas = c.prepareStatement(
                         "UPDATE account SET balance = ?, version = version + 1 WHERE id = 1 AND version = ?")) {
                long balance;
                long version;
                try (ResultSet rs = read.executeQuery()) {
                    rs.next();
                    balance = rs.getLong(1);
                    version = rs.getLong(2);
                }
                cas.setLong(1, balance + amount);
                cas.setLong(2, version);
                if (cas.executeUpdate() == 1) {
                    c.commit();
                    return;
                }
                c.rollback();
                optimisticRetries.incrementAndGet();
            }
        }
    }

    /** Lock the row on read: a second depositor waits at the SELECT until the first commits. */
    public void pessimisticDeposit(long amount) throws SQLException {
        try (Connection c = connect()) {
            long b = read(c, "SELECT balance FROM account WHERE id = 1 FOR UPDATE");
            write(c, b + amount);
            c.commit();
        }
    }

    /** Two transactions interleaved by hand on two connections: both read 100, both write 110. */
    public long interleavedLostUpdate() throws SQLException {
        try (Connection t1 = connect(); Connection t2 = connect()) {
            long b1 = read(t1, "SELECT balance FROM account WHERE id = 1");
            long b2 = read(t2, "SELECT balance FROM account WHERE id = 1");
            write(t1, b1 + 10);
            t1.commit();
            write(t2, b2 + 10); // t1 has committed, so there is no lock to wait for
            t2.commit();
        }
        return balance();
    }

    /** The same interleaving with version checks: T2's update matches 0 rows, so it retries from a fresh read. */
    public long interleavedOptimistic() throws SQLException {
        try (Connection t1 = connect(); Connection t2 = connect()) {
            long[] r1 = readWithVersion(t1);
            long[] r2 = readWithVersion(t2);
            casWrite(t1, r1[0] + 10, r1[1]);
            t1.commit();
            int updated = casWrite(t2, r2[0] + 10, r2[1]);
            t2.rollback();
            if (updated == 0) {
                optimisticRetries.incrementAndGet();
                optimisticDeposit(10);
            }
        }
        return balance();
    }

    private static long[] readWithVersion(Connection c) throws SQLException {
        try (Statement s = c.createStatement(); ResultSet rs = s.executeQuery("SELECT balance, version FROM account WHERE id = 1")) {
            rs.next();
            return new long[]{rs.getLong(1), rs.getLong(2)};
        }
    }

    private static int casWrite(Connection c, long balance, long version) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("UPDATE account SET balance = ?, version = version + 1 WHERE id = 1 AND version = ?")) {
            ps.setLong(1, balance);
            ps.setLong(2, version);
            return ps.executeUpdate();
        }
    }

    private static long read(Connection c, String sql) throws SQLException {
        try (Statement s = c.createStatement(); ResultSet rs = s.executeQuery(sql)) {
            rs.next();
            return rs.getLong(1);
        }
    }

    private static void write(Connection c, long balance) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("UPDATE account SET balance = ? WHERE id = 1")) {
            ps.setLong(1, balance);
            ps.executeUpdate();
        }
    }
}
