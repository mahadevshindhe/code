package com.sysdesign.availability.failover;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * Sends each request to a healthy endpoint and fails over to the next one when a call fails.
 * <p>
 * Passive health checking (outlier detection, like Envoy or an AWS ALB): after
 * {@code failureThreshold} consecutive failures an endpoint is ejected for {@code ejectionTime},
 * then gets traffic again; one success resets it.
 * Retrying on another endpoint is only safe for idempotent requests.
 */
public class FailoverClient<E> {

    public static class AllEndpointsFailedException extends RuntimeException {
        public AllEndpointsFailedException(String message, Throwable last) { super(message, last); }
    }

    private final class State {
        final E endpoint;
        int consecutiveFailures;
        Instant ejectedUntil = Instant.MIN;
        State(E endpoint) { this.endpoint = endpoint; }
        boolean healthy(Instant now) { return !now.isBefore(ejectedUntil); }
    }

    private final List<State> endpoints = new ArrayList<>();
    private final int failureThreshold;
    private final Duration ejectionTime;
    private final Clock clock;
    private int next;

    public FailoverClient(List<E> endpoints, int failureThreshold, Duration ejectionTime, Clock clock) {
        if (endpoints.isEmpty()) throw new IllegalArgumentException("need at least one endpoint");
        endpoints.forEach(e -> this.endpoints.add(new State(e)));
        this.failureThreshold = failureThreshold;
        this.ejectionTime = ejectionTime;
        this.clock = clock;
    }

    public synchronized <R> R call(Function<E, R> request) {
        Instant now = clock.instant();
        RuntimeException last = null;
        int start = next++ % endpoints.size();
        for (int i = 0; i < endpoints.size(); i++) {
            State s = endpoints.get((start + i) % endpoints.size());
            if (!s.healthy(now)) continue;
            try {
                R result = request.apply(s.endpoint);
                s.consecutiveFailures = 0;
                return result;
            } catch (RuntimeException e) {
                last = e;
                if (++s.consecutiveFailures >= failureThreshold) {
                    s.ejectedUntil = now.plus(ejectionTime);
                    s.consecutiveFailures = 0;
                }
            }
        }
        throw new AllEndpointsFailedException("no healthy endpoint could serve the request", last);
    }

    public synchronized List<E> healthyEndpoints() {
        Instant now = clock.instant();
        return endpoints.stream().filter(s -> s.healthy(now)).map(s -> s.endpoint).toList();
    }
}
