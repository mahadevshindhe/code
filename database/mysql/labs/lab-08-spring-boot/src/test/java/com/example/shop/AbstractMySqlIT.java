package com.example.shop;

import com.example.shop.domain.Customer;
import com.example.shop.domain.Product;
import com.example.shop.repo.CustomerRepository;
import com.example.shop.repo.ProductRepository;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.mysql.MySQLContainer;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * Topic 107: every integration test runs against a real MySQL 8.4 in Docker, never H2.
 * One container for the whole test run (static, started once), wired into Spring by @ServiceConnection.
 * Flyway migrates it at context start, so the migrations are tested too.
 */
@SpringBootTest
public abstract class AbstractMySqlIT {

    @ServiceConnection
    protected static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.4")
            .withDatabaseName("shop")
            .withCommand("--innodb-lock-wait-timeout=5");   // fail lock waits fast in tests (default 50 s)

    static {
        MYSQL.start();
    }

    private static final String[] TABLES = {"order_item", "payment", "orders", "outbox_event", "processed_event",
            "customer_order_stats", "audit_entry", "product", "customer"};

    @Autowired protected JdbcTemplate jdbc;
    @Autowired protected TransactionTemplate tx;
    @Autowired protected CustomerRepository customers;
    @Autowired protected ProductRepository products;
    @Autowired private EntityManagerFactory emf;

    @BeforeEach
    void cleanDatabase() {
        // one connection for all statements: FOREIGN_KEY_CHECKS is a session variable
        jdbc.execute((ConnectionCallback<Void>) c -> {
            try (Statement st = c.createStatement()) {
                st.execute("SET FOREIGN_KEY_CHECKS = 0");
                for (String t : TABLES) st.execute("TRUNCATE TABLE " + t);
                st.execute("SET FOREIGN_KEY_CHECKS = 1");
            }
            return null;
        });
    }

    protected Customer newCustomer(String email) {
        return customers.save(new Customer(email, "Test " + email, "IN"));
    }

    protected Product newProduct(String sku, String price, int stock) {
        return products.save(new Product(sku, "Product " + sku, new BigDecimal(price), stock));
    }

    protected int stockOf(long productId) {
        return jdbc.queryForObject("SELECT stock FROM product WHERE id = ?", Integer.class, productId);
    }

    /** Number of JDBC statements Hibernate prepared while running the action (N+1 detector). */
    protected long countStatements(Runnable action) {
        Statistics stats = emf.unwrap(SessionFactory.class).getStatistics();
        stats.clear();
        action.run();
        return stats.getPrepareStatementCount();
    }

    /** Direct root connection, outside Spring, for admin-style tests. */
    protected static Connection rootConnection() throws SQLException {
        return DriverManager.getConnection(MYSQL.getJdbcUrl(), "root", MYSQL.getPassword());
    }

    protected static String baseUrl() {
        return "jdbc:mysql://" + MYSQL.getHost() + ":" + MYSQL.getMappedPort(3306) + "/" + MYSQL.getDatabaseName();
    }
}
