package com.example.gateway.payment;

import java.util.concurrent.ThreadLocalRandom;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Lab only: changes the behaviour of the service at run time. No gateway route leads here.
 * Example: {"errorRate": 0.2, "delayMs": 300}
 */
@RestController
public class FaultInjector {

    public record Faults(double errorRate, long delayMs) {
    }

    private static final long MAX_DELAY_MS = 10_000;

    private volatile Faults faults = new Faults(0, 0);

    @PostMapping("/lab/faults")
    Faults change(@RequestBody Faults requested) {
        faults = requested;
        return faults;
    }

    void apply() {
        Faults current = faults;
        try {
            Thread.sleep(Math.clamp(current.delayMs(), 0, MAX_DELAY_MS));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        if (ThreadLocalRandom.current().nextDouble() < current.errorRate()) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Injected fault.");
        }
    }
}
