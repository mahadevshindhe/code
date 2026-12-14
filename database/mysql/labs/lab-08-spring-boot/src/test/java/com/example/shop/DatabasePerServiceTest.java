package com.example.shop;

import org.junit.jupiter.api.Test;

import java.sql.*;

import static org.assertj.core.api.Assertions.*;

/** Topics 80, 103: each service gets its own schema and an account that can reach nothing else. */
class DatabasePerServiceTest extends AbstractMySqlIT {

    @Test
    void inventoryServiceCannotReadTheOrderServiceSchema() throws SQLException {
        try (Connection root = rootConnection(); Statement st = root.createStatement()) {
            st.execute("DROP USER IF EXISTS 'inventory_svc'@'%'");
            st.execute("DROP DATABASE IF EXISTS inventory_svc");
            st.execute("CREATE DATABASE inventory_svc");
            st.execute("CREATE TABLE inventory_svc.stock_level (sku VARCHAR(40) PRIMARY KEY, qty INT NOT NULL)");
            st.execute("CREATE USER 'inventory_svc'@'%' IDENTIFIED BY 'Inv#Pass1'");
            st.execute("GRANT SELECT, INSERT, UPDATE, DELETE ON inventory_svc.* TO 'inventory_svc'@'%'");
        }
        String url = "jdbc:mysql://" + MYSQL.getHost() + ":" + MYSQL.getMappedPort(3306) + "/inventory_svc";
        try (Connection svc = DriverManager.getConnection(url, "inventory_svc", "Inv#Pass1");
             Statement st = svc.createStatement()) {
            st.executeUpdate("INSERT INTO stock_level VALUES ('SKU-1', 5)");          // own data: fine
            assertThatThrownBy(() -> st.executeQuery("SELECT COUNT(*) FROM shop.customer"))
                    .isInstanceOf(SQLSyntaxErrorException.class)
                    .satisfies(e -> assertThat(((SQLException) e).getErrorCode()).isEqualTo(1142));
            assertThatThrownBy(() -> st.execute("DROP TABLE stock_level"))           // and no DDL at runtime
                    .isInstanceOf(SQLSyntaxErrorException.class);
        }
    }
}
