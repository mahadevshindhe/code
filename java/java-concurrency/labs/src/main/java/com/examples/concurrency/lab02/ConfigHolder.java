package com.examples.concurrency.lab02;

import java.util.concurrent.atomic.AtomicReference;
import java.util.function.UnaryOperator;

/** Lab 02: safe publication of immutable state through an AtomicReference (copy-on-write). */
public final class ConfigHolder {

    private final AtomicReference<Config> current;

    public ConfigHolder(Config initial) {
        this.current = new AtomicReference<>(initial);
    }

    public Config get() {
        return current.get();
    }

    /** Lock-free read-modify-write: retries if another thread changed the config meanwhile. */
    public Config update(UnaryOperator<Config> change) {
        return current.updateAndGet(change);
    }
}
