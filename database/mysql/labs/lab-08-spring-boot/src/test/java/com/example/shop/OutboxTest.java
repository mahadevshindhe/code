package com.example.shop;

import com.example.shop.domain.OutOfStockException;
import com.example.shop.domain.OutboxEvent;
import com.example.shop.repo.OutboxRepository;
import com.example.shop.service.OrderService;
import com.example.shop.service.OutboxRelay;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.*;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.*;

/** Topic 104: the outbox row commits atomically with the order; concurrent relays never double-publish. */
class OutboxTest extends AbstractMySqlIT {

    @Autowired OrderService orderService;
    @Autowired OutboxRelay relay;
    @Autowired OutboxRepository outbox;

    @Test
    void eventIsWrittenInTheSameTransactionAsTheOrder() {
        long c = newCustomer("ob@example.com").getId();
        long p = newProduct("OB", "4.00", 1).getId();

        long orderId = orderService.placeOrder(c, p, 1);
        List<OutboxEvent> events = outbox.findByAggregateTypeAndAggregateId("Order", String.valueOf(orderId));
        assertThat(events).singleElement().satisfies(e -> {
            assertThat(e.getEventType()).isEqualTo("OrderPlaced");
            assertThat(e.getPayload()).contains("\"customerId\": " + c);   // MySQL normalizes JSON spacing
        });

        // second order fails (stock is 0): no order row, no event row, stock untouched
        assertThatThrownBy(() -> orderService.placeOrder(c, p, 1)).isInstanceOf(OutOfStockException.class);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM orders", Long.class)).isEqualTo(1);
        assertThat(outbox.count()).isEqualTo(1);
        assertThat(stockOf(p)).isZero();
    }

    @Test
    void concurrentRelaysSplitTheWorkWithSkipLocked() throws Exception {
        long c = newCustomer("relay@example.com").getId();
        long p = newProduct("RELAY", "1.00", 100).getId();
        for (int i = 0; i < 15; i++) orderService.placeOrder(c, p, 1);

        List<Long> publishedByA = Collections.synchronizedList(new ArrayList<>());
        List<Long> publishedByB = new ArrayList<>();
        CountDownLatch aHoldsItsBatch = new CountDownLatch(1);
        CountDownLatch bFinished = new CountDownLatch(1);

        try (ExecutorService pool = Executors.newSingleThreadExecutor()) {
            Future<Integer> relayA = pool.submit(() -> relay.publishBatch(10, e -> {
                publishedByA.add(e.getId());
                aHoldsItsBatch.countDown();
                IsolationLevelTest.await(bFinished);               // keep A's 10 rows locked while B runs
            }));
            aHoldsItsBatch.await();
            int b = relay.publishBatch(10, e -> publishedByB.add(e.getId()));
            bFinished.countDown();

            assertThat(relayA.get(10, TimeUnit.SECONDS)).isEqualTo(10);
            assertThat(b).isEqualTo(5);                            // SKIP LOCKED: only the unlocked rows
        }
        assertThat(publishedByA).doesNotContainAnyElementsOf(publishedByB);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event WHERE published_at IS NULL", Long.class)).isZero();
    }
}
