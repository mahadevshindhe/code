package com.designpatterns.structural.adapter.after;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CheckoutServiceTest {

    @Test
    void worksWithTheNativeImplementation() {
        assertEquals("Paid $12.50", new CheckoutService(new ModernPaymentGateway()).checkout(12.5));
    }

    @Test
    void adapterLetsLegacySystemBeUsedThroughTheSameInterface() {
        PaymentProcessor adapter = new LegacyPaymentAdapter(new LegacyPaymentSystem());
        assertEquals("LEGACY OK 1250 USD", new CheckoutService(adapter).checkout(12.5));
    }

    @Test
    void adapterRoundsToTheNearestCent() {
        PaymentProcessor adapter = new LegacyPaymentAdapter(new LegacyPaymentSystem());
        // 19.99 * 100 is 1998.999.. in binary; a plain (long) cast would charge 1998
        assertEquals("LEGACY OK 1999 USD", adapter.pay(19.99));
    }
}
