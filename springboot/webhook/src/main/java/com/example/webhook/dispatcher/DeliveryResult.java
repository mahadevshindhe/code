package com.example.webhook.dispatcher;

import java.time.Duration;

/** One HTTP attempt: statusCode is null when no response arrived (timeout, refused, DNS). */
record DeliveryResult(Integer statusCode, Duration retryAfter, String error, Duration duration) {

    boolean isSuccess() {
        return statusCode != null && statusCode >= 200 && statusCode < 300;
    }
}
