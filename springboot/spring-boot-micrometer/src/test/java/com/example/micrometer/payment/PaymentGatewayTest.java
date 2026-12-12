package com.example.micrometer.payment;

import io.micrometer.observation.tck.TestObservationRegistry;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static io.micrometer.observation.tck.TestObservationRegistryAssert.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Tests the instrumentation contract (names, key values, errors) without any metrics or tracing backend. */
class PaymentGatewayTest {

    private final TestObservationRegistry registry = TestObservationRegistry.create();
    private final PaymentGateway gateway = new PaymentGateway(registry);

    @Test
    void approvedPaymentIsObservedWithLowAndHighCardinalityKeyValues() {
        gateway.charge("card", new BigDecimal("42.00"));

        assertThat(registry)
                .hasObservationWithNameEqualTo("payment.charge")
                .that()
                .hasContextualNameEqualTo("charge card")
                .hasLowCardinalityKeyValue("payment.method", "card")
                .hasLowCardinalityKeyValue("outcome", "approved")
                .hasHighCardinalityKeyValue("payment.amount", "42.00")
                .hasBeenStarted()
                .hasBeenStopped()
                .doesNotHaveError();
    }

    @Test
    void declinedPaymentRecordsTheErrorOnTheObservation() {
        assertThatThrownBy(() -> gateway.charge("upi", new BigDecimal("5000")))
                .isInstanceOf(PaymentDeclinedException.class);

        assertThat(registry)
                .hasObservationWithNameEqualTo("payment.charge")
                .that()
                .hasLowCardinalityKeyValue("outcome", "declined")
                .hasError();
    }

    @Test
    void customConventionOverridesTheDefaultName() {
        PaymentGateway legacy = new PaymentGateway(registry, new PaymentObservationConvention() {
            @Override
            public String getName() {
                return "legacy.payment";
            }
        });

        legacy.charge("wallet", BigDecimal.TEN);

        assertThat(registry).hasObservationWithNameEqualTo("legacy.payment");
    }
}
