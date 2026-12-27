package com.architect.orm.lab09;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.dao.OptimisticLockingFailureException;
import org.testcontainers.postgresql.PostgreSQLContainer;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@SpringBootTest
class StockServiceTest {

    @TestConfiguration(proxyBeanMethods = false)
    static class Containers {
        @Bean
        @ServiceConnection
        PostgreSQLContainer postgres() {
            return new PostgreSQLContainer("postgres:18.7-alpine");
        }
    }

    @Autowired StockItemRepository items;
    @Autowired ReservationRepository reservations;
    @Autowired StockService service;

    @BeforeEach
    void seed() {
        reservations.deleteAll()
                .then(items.deleteAll())
                .then(items.save(StockItem.create("KB-1", 10)))
                .block();
    }

    @Test
    void thereIsNoIdentityMap() {
        StockItem first = items.findBySku("KB-1").block();
        StockItem second = items.findBySku("KB-1").block();

        assertThat(second).isEqualTo(first).isNotSameAs(first);
    }

    @Test
    void changesAreLostUnlessSavedExplicitly() {
        items.findBySku("KB-1").map(item -> item.take(3)).block();
        assertThat(quantity()).isEqualTo(10);

        items.findBySku("KB-1").map(item -> item.take(3)).flatMap(items::save).block();
        assertThat(quantity()).isEqualTo(7);
    }

    @Test
    void staleVersionIsRejected() {
        StockItem stale = items.findBySku("KB-1").block();
        items.save(stale.take(1)).block();

        StepVerifier.create(items.save(stale.take(2)))
                .expectError(OptimisticLockingFailureException.class)
                .verify();
    }

    @Test
    void concurrentReservationsNeverOversell() {
        Long reserved = Flux.range(0, 15)
                .flatMap(i -> service.reserve("KB-1", 1)
                        .onErrorResume(IllegalStateException.class, soldOut -> Mono.empty()))
                .count()
                .block();

        assertThat(reserved).isEqualTo(10);
        assertThat(quantity()).isZero();
        assertThat(service.view("KB-1").block().reservations()).hasSize(10);
    }

    @Test
    void failureRollsBackBothTables() {
        // Zero passes the domain check, then the second statement breaks the reservation constraint.
        StepVerifier.create(service.reserve("KB-1", 0)).expectError().verify();

        assertThat(items.findBySku("KB-1").block().version()).isZero();
        assertThat(reservations.count().block()).isZero();
    }

    private int quantity() {
        return items.findBySku("KB-1").block().quantity();
    }
}
