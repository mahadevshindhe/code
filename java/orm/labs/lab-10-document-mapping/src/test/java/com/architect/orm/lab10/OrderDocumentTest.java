package com.architect.orm.lab10;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.architect.orm.lab10.OrderDocument.CustomerSnapshot;
import com.architect.orm.lab10.OrderDocument.Line;
import java.math.BigDecimal;
import java.util.List;
import org.bson.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.testcontainers.mongodb.MongoDBContainer;

@SpringBootTest
class OrderDocumentTest {

    @TestConfiguration(proxyBeanMethods = false)
    static class Containers {
        @Bean
        @ServiceConnection
        MongoDBContainer mongoContainer() {
            return new MongoDBContainer("mongo:8.0");
        }
    }

    @Autowired OrderRepository orders;
    @Autowired MongoTemplate mongo;

    OrderDocument saved;

    @BeforeEach
    void seed() {
        orders.deleteAll();
        saved = orders.save(new OrderDocument(null, null, new CustomerSnapshot("c-1", "Acme"),
                List.of(line("KB-1", 2, "50.00"), line("MS-1", 1, "25.00")), "STORE"));
    }

    @Test
    void theAggregateIsOneDocument() {
        Document raw = mongo.getCollection("orders").find().first();

        assertThat(raw.getList("lines", Document.class)).hasSize(2);
        assertThat(raw.get("customer", Document.class).getString("nameAtOrderTime")).isEqualTo("Acme");
        assertThat(orders.findById(saved.id())).contains(saved);
    }

    @Test
    void staleVersionIsRejected() {
        orders.save(saved.withLine(line("HD-1", 1, "80.00")));

        assertThatThrownBy(() -> orders.save(saved.withLine(line("CB-1", 1, "5.00"))))
                .isInstanceOf(OptimisticLockingFailureException.class);
    }

    @Test
    void atomicPushChangesTheDocumentWithoutLoadingIt() {
        assertThat(orders.pushLine(saved.id(), line("HD-1", 1, "80.00"))).isEqualTo(1);

        OrderDocument updated = orders.findById(saved.id()).orElseThrow();
        assertThat(updated.lines()).hasSize(3);
        assertThat(updated.version()).isEqualTo(saved.version() + 1);
    }

    @Test
    void documentsFromAnOlderSchemaAreUpgradedOnRead() {
        mongo.getCollection("orders").insertOne(new Document("_id", "old-1")
                .append("version", 0L)
                .append("customer", new Document("customerId", "c-2").append("nameAtOrderTime", "Globex"))
                .append("lines", List.of()));

        assertThat(orders.findById("old-1").orElseThrow().channel()).isEqualTo(OrderDocument.DEFAULT_CHANNEL);
    }

    @Test
    void aggregationPipelineAnswersReportingQuestions() {
        orders.save(new OrderDocument(null, null, new CustomerSnapshot("c-2", "Globex"),
                List.of(line("KB-1", 1, "50.00")), "WEB"));

        var revenue = orders.revenueBySku();

        assertThat(revenue).extracting(OrderRepository.SkuRevenue::sku).containsExactly("KB-1", "MS-1");
        assertThat(revenue.getFirst().revenue()).isEqualByComparingTo("150.00");
    }

    private static Line line(String sku, int quantity, String unitPrice) {
        return new Line(sku, quantity, new BigDecimal(unitPrice));
    }
}
