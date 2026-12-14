package com.example.shop;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;

import javax.sql.DataSource;
import java.sql.*;

import static org.assertj.core.api.Assertions.*;

/** Topics 90, 91: JDBC building blocks, error codes, SQL injection, TLS. */
class JdbcBasicsTest extends AbstractMySqlIT {

    @Autowired DataSource dataSource;

    @Test
    void preparedStatementRoundTripAndMetadata() throws SQLException {
        try (Connection c = dataSource.getConnection()) {
            DatabaseMetaData md = c.getMetaData();
            System.out.printf("driver=%s %s, server=%s %s%n", md.getDriverName(), md.getDriverVersion(),
                    md.getDatabaseProductName(), md.getDatabaseProductVersion());
            assertThat(md.getDriverName()).contains("MySQL Connector/J");
            assertThat(md.getDatabaseProductVersion()).startsWith("8.4");

            try (PreparedStatement ins = c.prepareStatement(
                    "INSERT INTO customer (email, full_name, country) VALUES (?, ?, ?)", Statement.RETURN_GENERATED_KEYS)) {
                ins.setString(1, "ann@example.com");
                ins.setString(2, "Ann");
                ins.setString(3, "IN");
                assertThat(ins.executeUpdate()).isEqualTo(1);
                try (ResultSet keys = ins.getGeneratedKeys()) {
                    assertThat(keys.next()).isTrue();                    // AUTO_INCREMENT id
                }
            }
            try (PreparedStatement q = c.prepareStatement("SELECT full_name FROM customer WHERE email = ?")) {
                q.setString(1, "ann@example.com");
                try (ResultSet rs = q.executeQuery()) {
                    assertThat(rs.next()).isTrue();
                    assertThat(rs.getString(1)).isEqualTo("Ann");
                }
            }
        }
    }

    @Test
    void duplicateKeyCarriesSqlStateAndVendorCode() throws SQLException {
        newCustomer("dup@example.com");
        try (Connection c = dataSource.getConnection();
             PreparedStatement ps = c.prepareStatement("INSERT INTO customer (email, full_name, country) VALUES (?, 'x', 'IN')")) {
            ps.setString(1, "dup@example.com");
            assertThatThrownBy(ps::executeUpdate)
                    .isInstanceOf(SQLIntegrityConstraintViolationException.class)
                    .satisfies(e -> {
                        SQLException se = (SQLException) e;
                        assertThat(se.getSQLState()).isEqualTo("23000");   // portable: integrity violation
                        assertThat(se.getErrorCode()).isEqualTo(1062);     // MySQL: duplicate entry
                    });
        }
        // Spring translates the same error into its portable DataAccessException hierarchy
        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO customer (email, full_name, country) VALUES ('dup@example.com', 'x', 'IN')"))
                .isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void stringConcatenationIsInjectablePreparedStatementIsNot() throws SQLException {
        newCustomer("a@example.com");
        newCustomer("b@example.com");
        String attack = "nobody' OR '1'='1";
        try (Connection c = dataSource.getConnection()) {
            try (Statement st = c.createStatement();
                 ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM customer WHERE email = '" + attack + "'")) {
                rs.next();
                assertThat(rs.getInt(1)).isEqualTo(2);                     // leaked every row
            }
            try (PreparedStatement ps = c.prepareStatement("SELECT COUNT(*) FROM customer WHERE email = ?")) {
                ps.setString(1, attack);
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    assertThat(rs.getInt(1)).isZero();                     // treated as a literal value
                }
            }
        }
    }

    @Test
    void sslModeRequiredEncryptsTheConnection() throws SQLException {
        try (Connection c = DriverManager.getConnection(baseUrl() + "?sslMode=REQUIRED", MYSQL.getUsername(), MYSQL.getPassword());
             Statement st = c.createStatement();
             ResultSet rs = st.executeQuery(
                     "SELECT variable_value FROM performance_schema.session_status WHERE variable_name = 'Ssl_version'")) {
            rs.next();
            System.out.println("TLS version: " + rs.getString(1));
            assertThat(rs.getString(1)).startsWith("TLSv1.");
        }
        // Production: sslMode=VERIFY_IDENTITY plus a truststore, so the server certificate and host name are checked.
    }
}
