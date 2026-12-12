package com.sysdesign.scalability.stateless;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/** Spreads requests evenly over instances. Other algorithms are covered in Module 03. */
public class RoundRobinLoadBalancer<T> {

    private final List<T> targets;
    private final AtomicInteger next = new AtomicInteger();

    public RoundRobinLoadBalancer(List<T> targets) {
        if (targets.isEmpty()) throw new IllegalArgumentException("need at least one target");
        this.targets = List.copyOf(targets);
    }

    public T next() {
        return targets.get(Math.floorMod(next.getAndIncrement(), targets.size()));
    }
}
