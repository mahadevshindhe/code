package com.example.shop;

import com.example.shop.domain.OrderStatus;
import com.example.shop.repo.PaymentRepository;
import com.example.shop.service.PaymentGateway;
import com.example.shop.service.PlaceOrderSaga;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Topic 105: local transactions + compensation instead of a distributed transaction. */
class SagaTest extends AbstractMySqlIT {

    @Autowired PlaceOrderSaga saga;
    @Autowired PaymentRepository payments;

    @Test
    void successfulPaymentCompletesTheSaga() {
        long c = newCustomer("saga-ok@example.com").getId();
        long p = newProduct("SAGA-OK", "20.00", 5).getId();

        assertThat(saga.run(c, p, 2, (orderId, amount) -> { /* charged */ })).isEqualTo(PlaceOrderSaga.Outcome.PAID);

        assertThat(orderStatuses()).containsExactly(OrderStatus.PAID.name());
        assertThat(stockOf(p)).isEqualTo(3);
        assertThat(payments.findAll()).singleElement().satisfies(pay -> assertThat(pay.getStatus()).isEqualTo("CAPTURED"));
    }

    @Test
    void declinedPaymentRunsTheCompensation() {
        long c = newCustomer("saga-fail@example.com").getId();
        long p = newProduct("SAGA-FAIL", "20.00", 5).getId();
        PaymentGateway declining = (orderId, amount) -> { throw new PaymentGateway.PaymentDeclined("insufficient funds"); };

        assertThat(saga.run(c, p, 2, declining)).isEqualTo(PlaceOrderSaga.Outcome.CANCELLED);

        assertThat(orderStatuses()).containsExactly(OrderStatus.CANCELLED.name());   // semantic undo, row kept
        assertThat(stockOf(p)).isEqualTo(5);                                          // stock released
        assertThat(jdbc.queryForList("SELECT event_type FROM outbox_event ORDER BY id", String.class))
                .containsExactly("OrderPlaced", "OrderCancelled");                    // the world is told both
    }

    private List<String> orderStatuses() {
        return jdbc.queryForList("SELECT status FROM orders", String.class);
    }
}
