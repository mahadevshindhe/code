package com.example.micrometer.order;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

public record PlaceOrderRequest(
        @NotBlank String channel,
        @NotBlank String paymentMethod,
        @NotNull @Positive BigDecimal amount) {
}
