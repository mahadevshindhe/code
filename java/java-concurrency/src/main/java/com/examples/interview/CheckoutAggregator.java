package com.examples.interview;

import java.time.Duration;
import java.util.concurrent.StructuredTaskScope;
import java.util.concurrent.StructuredTaskScope.Subtask;

/**
 * Parallel service fan-out with fail-fast and a deadline (checkout aggregation).
 *
 * <p><b>Interview problem:</b> given a {@code userId} and {@code productId}, fetch the user
 * profile, inventory and pricing concurrently. If any required call fails or exceeds the SLA
 * timeout, cancel the sibling subtasks immediately so no orphan work or thread leaks remain.
 *
 * <p><b>Approach:</b> {@link StructuredTaskScope} (preview API) forks each call on its own
 * virtual thread. The {@link StructuredTaskScope.Joiner#awaitAllSuccessfulOrThrow()} joiner
 * cancels the scope on the first failure, and the scope's timeout cancels it when the deadline
 * passes. Closing the scope (try-with-resources) waits for every subtask to finish, so no
 * thread outlives {@link #loadContext}.
 *
 * <p>Compile and run with: {@code java --enable-preview CheckoutAggregator.java}
 */
public class CheckoutAggregator {

    /**
     * Combined result of the three downstream calls.
     *
     * @param userTier       membership tier of the user, e.g. {@code "PRO"}
     * @param availableStock units of the product in stock
     * @param priceCents     product price in cents, kept as a whole number to avoid
     *                       floating-point rounding
     */
    record CheckoutContext(String userTier, int availableStock, long priceCents) {
    }

    /**
     * Fetches user tier, stock and price in parallel and combines them.
     *
     * <p>All three calls must succeed within 400 ms. Total latency is that of the slowest
     * call, not the sum of all three.
     *
     * @param userId    user whose tier is looked up
     * @param productId product whose stock and price are looked up
     * @return the combined checkout context
     * @throws Exception if any subtask fails, the 400 ms deadline passes, or the calling
     *                   thread is interrupted; the remaining subtasks are cancelled first
     */
    public CheckoutContext loadContext(String userId, String productId) throws Exception {
        try (var scope = StructuredTaskScope.open(StructuredTaskScope.Joiner.awaitAllSuccessfulOrThrow(), cfg -> cfg.withTimeout(Duration.ofMillis(400)))) {
            Subtask<String> userTask = scope.fork(() -> fetchUserTier(userId));
            Subtask<Integer> stockTask = scope.fork(() -> fetchStock(productId));
            Subtask<Long> priceTask = scope.fork(() -> fetchPrice(productId));

            // Throws if any subtask fails, times out, or the owner thread is interrupted;
            // remaining subtasks are automatically cancelled when exiting the scope.
            scope.join();

            return new CheckoutContext(userTask.get(), stockTask.get(), priceTask.get());
        }
    }

    // Stubs for remote calls: the sleep stands in for network latency and makes them
    // respond to cancellation (an interrupt) the way a real blocking client would.

    /**
     * Simulated user-profile service call (~60 ms).
     */
    private String fetchUserTier(String userId) throws InterruptedException {
        Thread.sleep(60);
        return "PRO";
    }

    /**
     * Simulated inventory service call (~90 ms).
     */
    private Integer fetchStock(String productId) throws InterruptedException {
        Thread.sleep(90);
        return 14;
    }

    /**
     * Simulated pricing service call (~75 ms).
     */
    private Long fetchPrice(String productId) throws InterruptedException {
        Thread.sleep(75);
        return 4999L;
    }

    /**
     * Runs one aggregation and prints the result; expect it to take about 90 ms.
     */
    public static void main(String[] args) throws Exception {
        var aggregator = new CheckoutAggregator();
        System.out.println(aggregator.loadContext("u_101", "p_900"));
    }
}