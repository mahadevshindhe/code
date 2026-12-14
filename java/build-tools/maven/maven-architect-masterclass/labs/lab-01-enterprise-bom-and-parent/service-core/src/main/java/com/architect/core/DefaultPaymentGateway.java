package com.architect.core;

import com.architect.api.PaymentGateway;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;

public class DefaultPaymentGateway implements PaymentGateway {
    private final ObjectMapper mapper = new ObjectMapper();

    @Override
    public String authorize(String transactionId, long amountCents) {
        try {
            return mapper.writeValueAsString(Map.of(
                "txId", transactionId,
                "amountCents", amountCents,
                "status", "AUTHORIZED"
            ));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Serialization failed", e);
        }
    }
}
