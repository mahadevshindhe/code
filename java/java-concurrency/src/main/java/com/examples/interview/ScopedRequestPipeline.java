package com.examples.interview;

import java.util.concurrent.StructuredTaskScope;
import java.util.concurrent.StructuredTaskScope.Subtask;

/**
 * Request context propagation across virtual threads with {@link ScopedValue}.
 *
 * <p><b>Interview problem:</b> propagate immutable request metadata, such as a trace ID and the
 * authenticated tenant, across virtual-thread subtasks without {@code ThreadLocal} memory leaks
 * or mutable-state bugs.
 *
 * <p><b>Approach:</b> {@link #handleRequest} binds the trace and tenant IDs as scoped values for
 * the duration of one call. Subtasks forked in a {@link StructuredTaskScope} (preview API)
 * inside that call inherit the bindings, so they read the IDs with no extra parameters. Unlike
 * a {@code ThreadLocal}, a binding cannot be changed, and it ends when the call returns, so
 * nothing leaks to the next request that runs on the same thread.
 *
 * <p>Compile and run with: {@code java --enable-preview ScopedRequestPipeline.java}
 */
public class ScopedRequestPipeline {

    /** Trace ID of the current request; bound only inside {@link #handleRequest}. */
    private static final ScopedValue<String> TRACE_ID = ScopedValue.newInstance();
    /** Authenticated tenant of the current request; bound only inside {@link #handleRequest}. */
    private static final ScopedValue<String> TENANT_ID = ScopedValue.newInstance();

    /**
     * Dashboard built from two sections loaded in parallel.
     *
     * @param profile       the profile section
     * @param billingStatus the billing section
     */
    record DashboardSummary(String profile, String billingStatus) {}

    /**
     * Handles one request: binds its context, then loads the dashboard.
     *
     * @param traceId  trace ID that every subtask of this request can read
     * @param tenantId authenticated tenant that every subtask of this request can read
     * @return the dashboard for this request
     * @throws Exception if a section fails to load or the calling thread is interrupted
     */
    public DashboardSummary handleRequest(String traceId, String tenantId) throws Exception {
        return ScopedValue.where(TRACE_ID, traceId)
                .where(TENANT_ID, tenantId)
                .call(this::loadDashboard);
    }

    /**
     * Loads the profile and billing sections in parallel (about 50 ms in total). If one fails,
     * the other is cancelled. Must run inside {@link #handleRequest}, where the context is bound.
     */
    private DashboardSummary loadDashboard() throws Exception {
        try (var scope = StructuredTaskScope.open(
                StructuredTaskScope.Joiner.awaitAllSuccessfulOrThrow())) {

            // Forked virtual threads automatically inherit bound ScopedValues.
            Subtask<String> profile = scope.fork(() -> fetchSection("profile"));
            Subtask<String> billing = scope.fork(() -> fetchSection("billing"));

            scope.join();
            return new DashboardSummary(profile.get(), billing.get());
        }
    }

    /**
     * Simulated section call (~50 ms). It reads the trace and tenant IDs from the scoped values
     * rather than from parameters, which shows that the bindings reached the forked thread.
     * Called outside a binding, {@code get()} throws {@link java.util.NoSuchElementException}.
     */
    private String fetchSection(String section) throws InterruptedException {
        Thread.sleep(50);
        return section + " (trace=" + TRACE_ID.get() + ", tenant=" + TENANT_ID.get() + ")";
    }

    /** Handles one request and prints the dashboard; both sections show the same trace and tenant. */
    public static void main(String[] args) throws Exception {
        var pipeline = new ScopedRequestPipeline();
        System.out.println(pipeline.handleRequest("trc_7781", "org_acme"));
    }
}