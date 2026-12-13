package com.sysdesign.lb.algorithms;

/** What a load balancer knows about one backend. Mutable: the balancer updates it as requests start and finish. */
public final class Backend {

    private final String name;
    private final int weight;
    int inFlight;
    double ewmaLatencyMs;
    int smoothWeight; // running state of smooth weighted round robin

    public Backend(String name, int weight) {
        if (weight < 1) {
            throw new IllegalArgumentException("weight must be >= 1");
        }
        this.name = name;
        this.weight = weight;
    }

    public String name() {
        return name;
    }

    public int weight() {
        return weight;
    }

    public int inFlight() {
        return inFlight;
    }

    public double ewmaLatencyMs() {
        return ewmaLatencyMs;
    }

    public void requestStarted() {
        inFlight++;
    }

    /** EWMA with alpha 0.2: recent latency counts most, one outlier does not dominate. */
    public void requestFinished(double latencyMs) {
        inFlight--;
        ewmaLatencyMs = ewmaLatencyMs == 0 ? latencyMs : 0.8 * ewmaLatencyMs + 0.2 * latencyMs;
    }

    @Override
    public String toString() {
        return name;
    }
}
