package com.examples.concurrency.lab10;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.StructuredTaskScope;
import java.util.concurrent.StructuredTaskScope.Joiner;
import java.util.concurrent.StructuredTaskScope.Subtask;

/**
 * Lab 10: structured concurrency (preview in JDK 21-26; this lab targets JDK 26, JEP 525).
 *
 * <p>The scope is a lexical block: subtasks cannot outlive it. If one subtask fails, the scope
 * cancels (interrupts) its siblings and join() throws, so there are no orphaned threads, and
 * a thread dump shows the parent/child tree.
 */
public final class UserDashboard {

    public interface Backend {
        String profile(long userId) throws InterruptedException;

        List<String> orders(long userId) throws InterruptedException;

        String quoteFrom(String replica) throws InterruptedException;
    }

    public record Dashboard(String profile, List<String> orders) {
    }

    private final Backend backend;

    public UserDashboard(Backend backend) {
        this.backend = backend;
    }

    /** All-or-nothing fan-out: the default joiner fails fast and cancels the sibling. */
    public Dashboard load(long userId) throws InterruptedException {
        try (var scope = StructuredTaskScope.open()) {
            Subtask<String> profile = scope.fork(() -> backend.profile(userId));
            Subtask<List<String>> orders = scope.fork(() -> backend.orders(userId));
            scope.join();                                  // throws FailedException if any failed
            return new Dashboard(profile.get(), orders.get());
        }
    }

    /** Hedged read: first successful replica wins, the losers are cancelled. Whole scope has a deadline. */
    public String fastestQuote(List<String> replicas, Duration deadline) throws InterruptedException {
        try (var scope = StructuredTaskScope.open(Joiner.<String>anySuccessfulOrThrow(),
                cfg -> cfg.withTimeout(deadline))) {
            for (String r : replicas) {
                scope.fork(() -> backend.quoteFrom(r));
            }
            return scope.join();
        }
    }
}
