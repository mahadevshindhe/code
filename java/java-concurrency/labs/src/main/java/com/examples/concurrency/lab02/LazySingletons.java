package com.examples.concurrency.lab02;

import java.util.concurrent.atomic.AtomicInteger;

/** Lab 02: two correct lazy-initialization idioms. */
public final class LazySingletons {

    static final AtomicInteger CREATED = new AtomicInteger();

    /** Expensive object; counts constructions so tests can prove "exactly once". */
    public static final class Service {
        Service() {
            CREATED.incrementAndGet();
        }
    }

    // 1. Initialization-on-demand holder: the JVM's class-init lock gives laziness and safety for free.
    private static final class Holder {
        static final Service INSTANCE = new Service();
    }

    public static Service holderInstance() {
        return Holder.INSTANCE;
    }

    // 2. Double-checked locking: only correct because the field is volatile.
    private static volatile Service dclInstance;

    public static Service dclInstance() {
        Service local = dclInstance;          // one volatile read on the fast path
        if (local == null) {
            synchronized (LazySingletons.class) {
                local = dclInstance;
                if (local == null) {
                    dclInstance = local = new Service();
                }
            }
        }
        return local;
    }

    private LazySingletons() {
    }
}
