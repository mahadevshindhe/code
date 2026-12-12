package com.example.micrometer.order;

import java.math.BigDecimal;

public record Order(String id, String channel, String paymentMethod, BigDecimal amount, Status status) {

    public enum Status { PLACED, CANCELLED }

    Order cancelled() {
        return new Order(id, channel, paymentMethod, amount, Status.CANCELLED);
    }
}
