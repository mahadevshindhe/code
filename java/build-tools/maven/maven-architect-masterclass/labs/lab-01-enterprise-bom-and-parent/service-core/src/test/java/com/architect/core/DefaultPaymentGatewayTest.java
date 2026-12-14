package com.architect.core;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DefaultPaymentGatewayTest {
    @Test
    void shouldAuthorizeTransaction() {
        DefaultPaymentGateway gateway = new DefaultPaymentGateway();
        String payload = gateway.authorize("TX-9901", 15000L);
        assertTrue(payload.contains("AUTHORIZED"));
    }
}
