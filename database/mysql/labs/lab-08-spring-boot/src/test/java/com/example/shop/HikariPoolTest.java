package com.example.shop;

import com.zaxxer.hikari.HikariDataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLTransientConnectionException;
import java.sql.Statement;

import static org.assertj.core.api.Assertions.*;

/** Topics 56, 99: a deliberately tiny pool, so exhaustion and session leaks are easy to see. */
@SpringBootTest(properties = {
        "spring.datasource.hikari.maximum-pool-size=2",
        "spring.datasource.hikari.minimum-idle=2",
        "spring.datasource.hikari.connection-timeout=500"})
class HikariPoolTest extends AbstractMySqlIT {

    @Autowired DataSource dataSource;

    @Test
    void exhaustedPoolFailsFastInsteadOfQueueingForever() throws Exception {
        HikariDataSource hikari = (HikariDataSource) dataSource;
        try (Connection c1 = dataSource.getConnection(); Connection c2 = dataSource.getConnection()) {
            assertThat(hikari.getHikariPoolMXBean().getActiveConnections()).isEqualTo(2);
            long t0 = System.nanoTime();
            assertThatThrownBy(dataSource::getConnection)
                    .isInstanceOf(SQLTransientConnectionException.class)
                    .hasMessageContaining("Connection is not available");
            assertThat((System.nanoTime() - t0) / 1_000_000).isBetween(400L, 2_000L);   // connection-timeout
        }
        assertThat(hikari.getHikariPoolMXBean().getActiveConnections()).isZero();      // returned on close()
    }

    @Test
    void maxLifetimeIsShorterThanTheServerIdleTimeout() {
        HikariDataSource hikari = (HikariDataSource) dataSource;
        long waitTimeoutMs = jdbc.queryForObject("SELECT @@wait_timeout", Long.class) * 1000;
        System.out.printf("maxLifetime=%d ms, server wait_timeout=%d ms%n", hikari.getMaxLifetime(), waitTimeoutMs);
        assertThat(hikari.getMaxLifetime()).isLessThan(waitTimeoutMs);   // else the server kills pooled connections
    }

    @Test
    void sessionStateLeaksToTheNextBorrowerOfAPooledConnection() throws Exception {
        try (Connection c = dataSource.getConnection(); Statement st = c.createStatement()) {
            st.execute("SET @tenant = 'acme'");                      // "request 1" sets session state
        }
        try (Connection c = dataSource.getConnection(); Statement st = c.createStatement();   // "request 2"
             ResultSet rs = st.executeQuery("SELECT @tenant")) {
            rs.next();
            // Hikari hands the same thread its last connection back: request 2 inherits request 1's variable.
            // Same for temporary tables and SET SESSION ... : always reset what you set.
            assertThat(rs.getString(1)).isEqualTo("acme");
        }
    }
}
