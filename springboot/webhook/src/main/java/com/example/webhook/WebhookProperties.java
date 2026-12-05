package com.example.webhook;

import java.time.Duration;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** All webhook tuning in one place; the app refuses to start if a secret is missing or too short. */
@Validated
@ConfigurationProperties("webhook")
public record WebhookProperties(@Valid @NotNull Inbound inbound, @Valid @NotNull Outbound outbound) {

    public record Inbound(
            @NotBlank @Size(min = 32) String secret,
            @NotNull Duration tolerance,
            @Positive int batchSize) {
    }

    public record Outbound(
            @NotBlank @Size(min = 32) String secret,
            @NotBlank String targetUrl,
            @Min(1) int maxAttempts,
            @NotNull Duration baseDelay,
            @NotNull Duration maxDelay,
            @NotNull Duration lease,
            @Positive int batchSize,
            @NotNull Duration connectTimeout,
            @NotNull Duration readTimeout) {
    }
}
