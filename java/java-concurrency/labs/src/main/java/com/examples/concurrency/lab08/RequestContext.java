package com.examples.concurrency.lab08;

import java.util.concurrent.Callable;

/**
 * Lab 08: ScopedValue (final in JDK 25, JEP 506) instead of ThreadLocal for request context.
 * The binding is immutable and ends with the scope, so it cannot leak into the next request
 * that reuses a pooled thread, and child threads in a StructuredTaskScope inherit it cheaply.
 */
public final class RequestContext {

    public static final ScopedValue<String> TENANT = ScopedValue.newInstance();

    private RequestContext() {
    }

    public static <T> T runAs(String tenant, Callable<T> work) throws Exception {
        return ScopedValue.where(TENANT, tenant).call(work::call);
    }

    public static String currentTenant() {
        return TENANT.orElse("none");
    }
}
