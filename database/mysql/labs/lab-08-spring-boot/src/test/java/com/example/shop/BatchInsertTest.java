package com.example.shop;

import org.junit.jupiter.api.Test;

import java.sql.*;

import static org.assertj.core.api.Assertions.assertThat;

/** Topic 58: JDBC batching, with and without Connector/J's rewriteBatchedStatements. */
class BatchInsertTest extends AbstractMySqlIT {

    static final int ROWS = 5_000;

    record Result(long statementsSeenByServer, long millis) {}

    @Test
    void rewriteBatchedStatementsTurnsTheBatchIntoMultiRowInserts() throws SQLException {
        jdbc.execute("CREATE TABLE IF NOT EXISTS batch_demo (id BIGINT AUTO_INCREMENT PRIMARY KEY, payload VARCHAR(40) NOT NULL)");
        jdbc.execute("TRUNCATE TABLE batch_demo");

        Result plain = insertBatch(false);
        Result rewritten = insertBatch(true);
        System.out.printf("plain batch: %d INSERT statements, %d ms | rewritten: %d statements, %d ms%n",
                plain.statementsSeenByServer(), plain.millis(), rewritten.statementsSeenByServer(), rewritten.millis());

        assertThat(plain.statementsSeenByServer()).isEqualTo(ROWS);             // one INSERT per row
        assertThat(rewritten.statementsSeenByServer()).isLessThan(ROWS / 100);  // INSERT ... VALUES (...),(...),...
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM batch_demo", Long.class)).isEqualTo(2L * ROWS);
    }

    Result insertBatch(boolean rewrite) throws SQLException {
        String url = baseUrl() + "?rewriteBatchedStatements=" + rewrite;
        try (Connection c = DriverManager.getConnection(url, MYSQL.getUsername(), MYSQL.getPassword())) {
            long before = comInsert(c);
            long t0 = System.nanoTime();
            c.setAutoCommit(false);                                   // one transaction, not one fsync per row
            try (PreparedStatement ps = c.prepareStatement("INSERT INTO batch_demo (payload) VALUES (?)")) {
                for (int i = 0; i < ROWS; i++) {
                    ps.setString(1, "row " + i);
                    ps.addBatch();
                    if (i % 1000 == 999) ps.executeBatch();          // chunks keep memory and packet size bounded
                }
                ps.executeBatch();
            }
            c.commit();
            long millis = (System.nanoTime() - t0) / 1_000_000;
            return new Result(comInsert(c) - before, millis);
        }
    }

    static long comInsert(Connection c) throws SQLException {
        try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery("SHOW SESSION STATUS LIKE 'Com_insert'")) {
            rs.next();
            return rs.getLong(2);
        }
    }
}
