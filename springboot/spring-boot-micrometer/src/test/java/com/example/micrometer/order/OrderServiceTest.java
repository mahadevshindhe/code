package com.example.micrometer.order;

import com.example.micrometer.payment.PaymentDeclinedException;
import com.example.micrometer.payment.PaymentGateway;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.micrometer.observation.ObservationRegistry;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Unit test with SimpleMeterRegistry: assert the meters your dashboards and alerts depend on. */
class OrderServiceTest {

    private final MeterRegistry registry = new SimpleMeterRegistry();
    private final OrderService service = new OrderService(registry, new PaymentGateway(ObservationRegistry.NOOP));

    @Test
    void placingAnOrderCountsItAndRecordsItsAmount() {
        service.place(new PlaceOrderRequest("web", "card", new BigDecimal("120")));

        assertThat(registry.get("orders.placed").tag("channel", "web").counter().count()).isEqualTo(1);
        assertThat(registry.get("orders.amount").summary().totalAmount()).isEqualTo(120);
        assertThat(registry.get("orders.stored").gauge().value()).isEqualTo(1);
        assertThat(registry.get("orders.in.flight").gauge().value()).isZero();
    }

    @Test
    void unknownChannelIsCollapsedToOtherToBoundCardinality() {
        service.place(new PlaceOrderRequest("Smart-Fridge-v7", "card", BigDecimal.ONE));

        assertThat(registry.get("orders.placed").tag("channel", "other").counter().count()).isEqualTo(1);
        assertThat(registry.find("orders.placed").tag("channel", "Smart-Fridge-v7").counter()).isNull();
    }

    @Test
    void declinedPaymentIsCountedAsFailureWithReason() {
        assertThatThrownBy(() -> service.place(new PlaceOrderRequest("mobile", "card", new BigDecimal("9999"))))
                .isInstanceOf(PaymentDeclinedException.class);

        assertThat(registry.get("orders.failed").tags("channel", "mobile", "reason", "payment_declined").counter().count())
                .isEqualTo(1);
        assertThat(registry.find("orders.placed").counter()).isNull();
        assertThat(registry.get("orders.in.flight").gauge().value()).isZero(); // finally block ran
    }

    @Test
    void longTaskTimerIsRegisteredAndIdleWhenNoReportRuns() {
        assertThat(registry.get("orders.report.generation").longTaskTimer().activeTasks()).isZero();
    }
}
