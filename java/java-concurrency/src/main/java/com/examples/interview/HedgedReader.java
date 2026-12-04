package com.examples.interview;

import java.util.List;
import java.util.concurrent.StructuredTaskScope;

/**
 * Hedged, first-success replica read (low-latency search or storage).
 *
 * <p><b>Interview problem:</b> query several storage replicas or search shards concurrently,
 * return the first successful response, and cancel the slower peers once a winner completes.
 *
 * <p><b>Approach:</b> {@link StructuredTaskScope} (preview API) forks one subtask per replica.
 * The {@link StructuredTaskScope.Joiner#anySuccessfulOrThrow()} joiner cancels the scope as
 * soon as one subtask succeeds, so the slower replicas are interrupted. A replica that fails
 * does not end the read; the joiner keeps waiting for another to succeed. Closing the scope
 * (try-with-resources) waits for every subtask to finish, so no thread outlives
 * {@link #readFastest}.
 *
 * <p>Compile and run with: {@code java --enable-preview HedgedReader.java}
 */
public class HedgedReader {

    /**
     * Reads {@code key} from all replicas at once and returns the first successful answer.
     *
     * <p>Latency is that of the fastest healthy replica. There is no deadline: if every
     * replica is slow, so is this call.
     *
     * @param key      key to look up
     * @param replicas names of the replicas to query, one subtask each
     * @return the value from the first replica to succeed
     * @throws Exception if every replica fails, {@code replicas} is empty, or the calling
     *                   thread is interrupted
     */
    public String readFastest(String key, List<String> replicas) throws Exception {
        try (var scope = StructuredTaskScope.open(
                StructuredTaskScope.Joiner.<String>anySuccessfulOrThrow())) {

            for (String replica : replicas) {
                scope.fork(() -> queryReplica(replica, key));
            }

            // Returns the first successful result and cancels remaining subtasks.
            return scope.join();
        }
    }

    /**
     * Simulated replica call. A replica whose name ends in {@code us-east} answers in ~45 ms,
     * any other in ~180 ms; one whose name contains {@code degraded} fails after its delay.
     * The sleep also lets the call be cancelled by an interrupt, as a real blocking client
     * would be.
     */
    private String queryReplica(String replica, String key) throws InterruptedException {
        long latencyMs = replica.endsWith("us-east") ? 45 : 180;
        Thread.sleep(latencyMs);
        if (replica.contains("degraded")) {
            throw new RuntimeException("Replica timeout on " + replica);
        }
        return "[" + replica + "] value-for-" + key;
    }

    /**
     * Queries one failing and two healthy replicas. Prints the {@code replica-us-east} value
     * after about 45 ms; the other two are cancelled.
     */
    public static void main(String[] args) throws Exception {
        var reader = new HedgedReader();
        String result = reader.readFastest(
                "session:42",
                List.of("replica-degraded", "replica-us-east", "replica-eu-west"));
        System.out.println(result);
    }
}