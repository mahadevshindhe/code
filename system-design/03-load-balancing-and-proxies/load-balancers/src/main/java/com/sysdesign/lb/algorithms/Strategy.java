package com.sysdesign.lb.algorithms;

import java.util.List;
import java.util.Random;

/** A load-balancing algorithm: given the backends and the client's key (e.g. its IP), choose one. */
@FunctionalInterface
public interface Strategy {

    Backend pick(List<Backend> backends, long clientKey);

    /** Each backend in turn. Ignores load and speed. */
    static Strategy roundRobin() {
        int[] next = {0};
        return (backends, key) -> backends.get(Math.floorMod(next[0]++, backends.size()));
    }

    /** NGINX's smooth weighted round robin: weights 5:1:1 give a a b a c a a, not a a a a a b c. */
    static Strategy weightedRoundRobin() {
        return (backends, key) -> {
            int total = 0;
            Backend best = null;
            for (Backend b : backends) {
                b.smoothWeight += b.weight();
                total += b.weight();
                if (best == null || b.smoothWeight > best.smoothWeight) {
                    best = b;
                }
            }
            best.smoothWeight -= total;
            return best;
        };
    }

    static Strategy random(Random random) {
        return (backends, key) -> backends.get(random.nextInt(backends.size()));
    }

    /** Fewest requests in flight: slow backends accumulate in-flight work, so they get less. */
    static Strategy leastConnections() {
        return (backends, key) -> {
            Backend best = backends.getFirst();
            for (Backend b : backends) {
                if (b.inFlight < best.inFlight) {
                    best = b;
                }
            }
            return best;
        };
    }

    /** Power of two choices: sample two at random, take the less loaded. Nearly as good as least-connections, needs no global scan or shared state. */
    static Strategy powerOfTwoChoices(Random random) {
        return (backends, key) -> {
            Backend a = backends.get(random.nextInt(backends.size()));
            Backend b = backends.get(random.nextInt(backends.size()));
            return a.inFlight <= b.inFlight ? a : b;
        };
    }

    /** Expected wait = observed latency x (queue + 1), the idea behind Finagle's and Linkerd's "peak EWMA". */
    static Strategy leastResponseTime() {
        return (backends, key) -> {
            Backend best = backends.getFirst();
            for (Backend b : backends) {
                if (b.ewmaLatencyMs * (b.inFlight + 1) < best.ewmaLatencyMs * (best.inFlight + 1)) {
                    best = b;
                }
            }
            return best;
        };
    }

    /** Same client, same backend (session affinity without cookies). Moves most clients when the pool changes. */
    static Strategy ipHash() {
        return (backends, key) -> backends.get(Math.floorMod(Long.hashCode(key * 0x9E3779B97F4A7C15L), backends.size()));
    }
}
