package com.sysdesign.lb.sim;

import com.sysdesign.lb.algorithms.Backend;
import com.sysdesign.lb.algorithms.Strategy;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.PriorityQueue;
import java.util.Random;

/**
 * Discrete-event simulation of a load balancer in front of backends that each run a fixed number of
 * worker threads with a FIFO queue. Poisson arrivals, exponential service times. Deterministic for a seed.
 */
public final class LoadSimulator {

    /** meanServiceMs: how fast this backend is; one slow one models GC pauses, a noisy neighbour or a bad host. */
    public record BackendSpec(String name, double meanServiceMs, int workers) {
    }

    public record Result(String strategy, double meanMs, double p50Ms, double p99Ms, double[] share) {
    }

    private record Completion(double time, int backend, double latencyMs) {
    }

    private LoadSimulator() {
    }

    public static Result run(String label, Strategy strategy, List<BackendSpec> specs, double requestsPerSec,
                             int requests, int clients, long seed) {
        Random random = new Random(seed);
        List<Backend> backends = new ArrayList<>();
        List<PriorityQueue<Double>> workerFreeAt = new ArrayList<>();
        for (BackendSpec s : specs) {
            backends.add(new Backend(s.name(), 1));
            PriorityQueue<Double> workers = new PriorityQueue<>();
            for (int w = 0; w < s.workers(); w++) {
                workers.add(0.0);
            }
            workerFreeAt.add(workers);
        }
        PriorityQueue<Completion> completions = new PriorityQueue<>((a, b) -> Double.compare(a.time(), b.time()));
        double[] latencies = new double[requests];
        int[] counts = new int[specs.size()];
        double now = 0;
        for (int i = 0; i < requests; i++) {
            now += -Math.log(1 - random.nextDouble()) * 1000 / requestsPerSec;
            // The balancer learns about finished requests before routing the next one.
            while (!completions.isEmpty() && completions.peek().time() <= now) {
                Completion c = completions.poll();
                backends.get(c.backend()).requestFinished(c.latencyMs());
            }
            Backend chosen = strategy.pick(backends, random.nextInt(clients));
            int b = backends.indexOf(chosen);
            double start = Math.max(now, workerFreeAt.get(b).poll());
            double finish = start + -Math.log(1 - random.nextDouble()) * specs.get(b).meanServiceMs();
            workerFreeAt.get(b).add(finish);
            chosen.requestStarted();
            completions.add(new Completion(finish, b, finish - now));
            latencies[i] = finish - now;
            counts[b]++;
        }
        Arrays.sort(latencies);
        double[] share = Arrays.stream(counts).mapToDouble(c -> (double) c / requests).toArray();
        return new Result(label, Arrays.stream(latencies).average().orElse(0),
                latencies[(int) (requests * 0.50)], latencies[(int) (requests * 0.99)], share);
    }
}
