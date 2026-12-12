package com.sysdesign.grpc.deadline;

import java.util.List;

/**
 * A call chain gateway -> orders -> inventory -> pricing, in simulated time.
 * gRPC sends the remaining deadline on every hop (the grpc-timeout header), so when the
 * caller gives up, every server downstream stops too. Fixed per-hop timeouts don't.
 */
public final class DeadlinePropagation {

    private DeadlinePropagation() {
    }

    /** One service: it does {@code workMs} of its own work, then calls the next hop. */
    public record Hop(String service, long workMs) {
    }

    public record Outcome(String status, long clientWaitedMs, long serverWorkMs, String cancelledAt, int hopsCalled) {
        public long wastedWorkMs() {
            return status.equals("OK") ? 0 : serverWorkMs;
        }
    }

    /**
     * @param propagate true: each hop inherits the caller's remaining deadline and is cancelled when it passes.
     *                  false: each hop has its own generous timeout, so work continues after the client gave up.
     */
    public static Outcome call(List<Hop> chain, long clientDeadlineMs, boolean propagate) {
        long total = chain.stream().mapToLong(Hop::workMs).sum();
        if (total <= clientDeadlineMs) {
            return new Outcome("OK", total, total, null, chain.size());
        }
        if (!propagate) {
            // The client sees DEADLINE_EXCEEDED, but every server finishes its work for nobody.
            return new Outcome("DEADLINE_EXCEEDED", clientDeadlineMs, total, null, chain.size());
        }
        long elapsed = 0;
        for (int i = 0; i < chain.size(); i++) {
            Hop hop = chain.get(i);
            if (elapsed + hop.workMs() > clientDeadlineMs) {
                return new Outcome("DEADLINE_EXCEEDED", clientDeadlineMs, clientDeadlineMs, hop.service(), i + 1);
            }
            elapsed += hop.workMs();
        }
        throw new IllegalStateException("unreachable");
    }
}
