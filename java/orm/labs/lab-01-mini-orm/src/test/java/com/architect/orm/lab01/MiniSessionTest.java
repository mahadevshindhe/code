package com.architect.orm.lab01;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class MiniSessionTest {

    @Table("product")
    static class Product {
        @Id
        Long id;
        String name;
        BigDecimal price;

        Product() {
        }

        Product(Long id, String name, BigDecimal price) {
            this.id = id;
            this.name = name;
            this.price = price;
        }
    }

    Connection connection;
    MiniSession session;

    @BeforeEach
    void openSession() throws SQLException {
        connection = DriverManager.getConnection("jdbc:h2:mem:");
        try (var statement = connection.createStatement()) {
            statement.execute("create table product (id bigint primary key, name varchar(100), price numeric(10, 2))");
            statement.execute("insert into product values (1, 'Keyboard', 50.00)");
        }
        session = new MiniSession(connection);
    }

    @AfterEach
    void close() throws SQLException {
        connection.close();
    }

    @Test
    void identityMapReturnsTheSameInstanceAndQueriesOnce() throws SQLException {
        Product first = session.find(Product.class, 1L);
        Product second = session.find(Product.class, 1L);

        assertThat(second).isSameAs(first);
        assertThat(session.executedSql()).hasSize(1);
    }

    @Test
    void dirtyCheckingUpdatesOnlyChangedColumns() throws SQLException {
        session.find(Product.class, 1L).price = new BigDecimal("45.00");

        session.commit();

        assertThat(session.executedSql()).last().isEqualTo("update product set price = ? where id = ?");
        assertThat(new MiniSession(connection).find(Product.class, 1L).price).isEqualByComparingTo("45.00");
    }

    @Test
    void unchangedEntitiesProduceNoSql() throws SQLException {
        session.find(Product.class, 1L);

        session.commit();

        assertThat(session.executedSql()).hasSize(1).first().asString().startsWith("select");
    }

    @Test
    void persistIsWrittenAtFlushNotBefore() throws SQLException {
        session.persist(new Product(2L, "Mouse", null));
        assertThat(session.executedSql()).isEmpty();

        session.flush();
        session.flush();

        assertThat(session.executedSql()).containsExactly("insert into product (id, name, price) values (?, ?, ?)");
    }

    @Test
    void removeHidesTheEntityThenDeletesTheRow() throws SQLException {
        session.remove(session.find(Product.class, 1L));
        assertThat(session.find(Product.class, 1L)).isNull();

        session.commit();

        assertThat(new MiniSession(connection).find(Product.class, 1L)).isNull();
    }

    @Test
    void failedFlushRollsBackTheWholeUnitOfWork() throws SQLException {
        session.persist(new Product(2L, "Mouse", BigDecimal.TEN));
        session.persist(new Product(1L, "Duplicate key", BigDecimal.ONE));

        assertThatThrownBy(session::commit).isInstanceOf(SQLException.class);

        assertThat(new MiniSession(connection).find(Product.class, 2L)).isNull();
    }

    @Test
    void changingAManagedIdentifierIsRejected() throws SQLException {
        session.find(Product.class, 1L).id = 99L;

        assertThatThrownBy(session::flush).isInstanceOf(IllegalStateException.class);
    }
}
