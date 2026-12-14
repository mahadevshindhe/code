package com.examples.concurrency.lab07;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;

/** Lab 07: thenApply vs thenCompose vs thenCombine, and where exceptions surface. */
public final class Pipelines {

    private Pipelines() {
    }

    public record User(long id, String name) {
    }

    public record Order(long userId, int items) {
    }

    public static CompletableFuture<User> findUser(long id, Executor ex) {
        return CompletableFuture.supplyAsync(() -> {
            if (id < 0) {
                throw new IllegalArgumentException("bad id " + id);
            }
            return new User(id, "user-" + id);
        }, ex);
    }

    public static CompletableFuture<Order> lastOrder(User u, Executor ex) {
        return CompletableFuture.supplyAsync(() -> new Order(u.id(), 3), ex);
    }

    public static CompletableFuture<Integer> loyaltyPoints(long id, Executor ex) {
        return CompletableFuture.supplyAsync(() -> (int) id * 10, ex);
    }

    /** thenCompose flattens the dependent async call; thenCombine joins an independent one. */
    public static CompletableFuture<String> summary(long id, Executor ex) {
        CompletableFuture<Order> order = findUser(id, ex).thenCompose(u -> lastOrder(u, ex));
        CompletableFuture<Integer> points = loyaltyPoints(id, ex);
        return order.thenCombine(points, (o, p) -> "user " + o.userId() + ": " + o.items() + " items, " + p + " points")
                .handle((value, ex2) -> {
                    if (ex2 == null) {
                        return value;
                    }
                    // downstream stages see the failure wrapped in CompletionException
                    Throwable cause = ex2 instanceof CompletionException && ex2.getCause() != null ? ex2.getCause() : ex2;
                    return "unavailable: " + cause.getMessage();
                });
    }
}
