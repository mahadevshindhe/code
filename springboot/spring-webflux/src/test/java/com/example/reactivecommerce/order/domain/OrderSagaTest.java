package com.example.reactivecommerce.order.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.example.reactivecommerce.order.domain.Order.SagaStep;
import com.example.reactivecommerce.order.domain.Order.Status;
import com.example.reactivecommerce.shared.Money;
import com.example.reactivecommerce.shared.events.CommerceMessage;
import com.example.reactivecommerce.shared.events.CommerceMessage.AuthorizePayment;
import com.example.reactivecommerce.shared.events.CommerceMessage.CreateShipment;
import com.example.reactivecommerce.shared.events.CommerceMessage.InventoryRejected;
import com.example.reactivecommerce.shared.events.CommerceMessage.InventoryReserved;
import com.example.reactivecommerce.shared.events.CommerceMessage.OrderCancelled;
import com.example.reactivecommerce.shared.events.CommerceMessage.OrderConfirmed;
import com.example.reactivecommerce.shared.events.CommerceMessage.OrderPlaced;
import com.example.reactivecommerce.shared.events.CommerceMessage.PaymentAuthorized;
import com.example.reactivecommerce.shared.events.CommerceMessage.PaymentDeclined;
import com.example.reactivecommerce.shared.events.CommerceMessage.ReleaseInventory;
import com.example.reactivecommerce.shared.events.CommerceMessage.ReserveInventory;
import com.example.reactivecommerce.shared.events.CommerceMessage.ShipmentCreated;
import com.example.reactivecommerce.shared.events.CommerceMessage.ShipmentFailed;
import com.example.reactivecommerce.shared.events.CommerceMessage.VoidPayment;

/** Every saga transition and compensation, as plain function calls. */
class OrderSagaTest {

    private static final Instant NOW = Instant.parse("2026-12-03T10:00:00Z");
    private final Order placed = Order.place(UUID.randomUUID(), "key-12345678",
            List.of(new Order.Line(UUID.randomUUID(), 2, Money.of("10.00", "EUR"))), "fastship", NOW);
    private final UUID id = placed.id();

    @Test
    void happyPathRunsInventoryPaymentShipmentThenConfirms() {
        Order o = step(placed, new OrderPlaced(id, placed.customerId(), List.of(), placed.total(), "fastship"),
                SagaStep.AWAITING_INVENTORY, ReserveInventory.class);
        o = step(o, new InventoryReserved(id), SagaStep.AWAITING_PAYMENT, AuthorizePayment.class);
        o = step(o, new PaymentAuthorized(id, "PAY-1"), SagaStep.AWAITING_SHIPMENT, CreateShipment.class);
        assertThat(o.paymentReference()).isEqualTo("PAY-1");
        o = step(o, new ShipmentCreated(id, "TRACK-1"), SagaStep.COMPLETED, OrderConfirmed.class);
        assertThat(o.status()).isEqualTo(Status.CONFIRMED);
        assertThat(o.trackingNumber()).isEqualTo("TRACK-1");
        assertThat(o.total()).isEqualTo(Money.of("20.00", "EUR"));
    }

    @Test
    void rejectedInventoryCancelsWithoutCompensation() {
        Order o = placed.advance(SagaStep.AWAITING_INVENTORY, NOW);
        var decision = OrderSaga.decide(o, new InventoryRejected(id, "no stock"), NOW).orElseThrow();
        assertThat(decision.order().status()).isEqualTo(Status.CANCELLED);
        assertThat(decision.outgoing()).map(m -> (Class) m.getClass()).containsExactly(OrderCancelled.class);
    }

    @Test
    void declinedPaymentReleasesInventory() {
        Order o = placed.advance(SagaStep.AWAITING_PAYMENT, NOW);
        var decision = OrderSaga.decide(o, new PaymentDeclined(id, "limit"), NOW).orElseThrow();
        assertThat(decision.order().failureReason()).isEqualTo("limit");
        assertThat(decision.outgoing()).map(m -> (Class) m.getClass()).containsExactly(ReleaseInventory.class, OrderCancelled.class);
    }

    @Test
    void failedShipmentUndoesPaymentThenInventory() {
        Order o = placed.paymentAuthorized("PAY-1", NOW);
        var decision = OrderSaga.decide(o, new ShipmentFailed(id, "carrier down"), NOW).orElseThrow();
        assertThat(decision.outgoing()).map(m -> (Class) m.getClass())
                .containsExactly(VoidPayment.class, ReleaseInventory.class, OrderCancelled.class);
    }

    @Test
    void eventsThatDoNotFitTheCurrentStepAreIgnored() {
        Order confirmed = placed.confirm("T", NOW);
        assertThat(OrderSaga.decide(confirmed, new PaymentDeclined(id, "late"), NOW)).isEmpty();      // late arrival
        assertThat(OrderSaga.decide(confirmed, new OrderConfirmed(id, null, "T"), NOW)).isEmpty();    // the saga's own event
        Order awaitingPayment = placed.advance(SagaStep.AWAITING_PAYMENT, NOW);
        assertThat(OrderSaga.decide(awaitingPayment, new InventoryReserved(id), NOW)).isEmpty();     // duplicate
    }

    private static Order step(Order o, CommerceMessage event, SagaStep expected, Class<?> command) {
        var decision = OrderSaga.decide(o, event, NOW).orElseThrow();
        assertThat(decision.order().sagaStep()).isEqualTo(expected);
        assertThat(decision.outgoing()).singleElement().isInstanceOf(command);
        return decision.order();
    }
}
