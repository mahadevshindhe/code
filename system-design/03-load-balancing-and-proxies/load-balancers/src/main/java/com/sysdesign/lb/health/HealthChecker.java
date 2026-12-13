package com.sysdesign.lb.health;

import java.time.Duration;

/**
 * Active health checking as HAProxy, NGINX Plus, Envoy and cloud load balancers do it: a backend is
 * marked down after {@code fall} consecutive failed checks and up again after {@code rise} successes,
 * so one dropped probe does not flap it.
 */
public final class HealthChecker {

    public enum State { HEALTHY, UNHEALTHY }

    private final int rise;
    private final int fall;
    private State state = State.HEALTHY;
    private int streak;

    public HealthChecker(int rise, int fall) {
        this.rise = rise;
        this.fall = fall;
    }

    /** Feeds one probe result; returns the state after it. */
    public State record(boolean success) {
        boolean agrees = (state == State.HEALTHY) == success;
        streak = agrees ? 0 : streak + 1;
        if (state == State.HEALTHY && streak >= fall) {
            state = State.UNHEALTHY;
            streak = 0;
        } else if (state == State.UNHEALTHY && streak >= rise) {
            state = State.HEALTHY;
            streak = 0;
        }
        return state;
    }

    public State state() {
        return state;
    }

    /** Worst case to stop sending traffic to a dead backend: it dies just after a probe, then {@code fall} probes must time out. */
    public static Duration detectionTime(Duration interval, Duration timeout, int fall) {
        return interval.multipliedBy(fall).plus(timeout);
    }

    /**
     * Slow start: a backend that just came up (cold JIT, empty caches, small connection pools) gets its
     * weight ramped linearly over the window instead of a full share immediately.
     */
    public static int slowStartWeight(int weight, Duration sinceHealthy, Duration window) {
        if (sinceHealthy.compareTo(window) >= 0) {
            return weight;
        }
        return Math.max(1, (int) (weight * sinceHealthy.toMillis() / window.toMillis()));
    }
}
