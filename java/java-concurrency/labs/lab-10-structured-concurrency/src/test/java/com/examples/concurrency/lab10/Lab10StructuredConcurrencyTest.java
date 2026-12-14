package com.examples.concurrency.lab10;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.StructuredTaskScope;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@Timeout(20)
class Lab10StructuredConcurrencyTest {

    /** Base backend: every call hangs until interrupted, so tests prove cancellation happened. */
    static class Hanging implements UserDashboard.Backend {
        final CountDownLatch interrupted = new CountDownLatch(1);

        String hang() throws InterruptedException {
            try {
                new CountDownLatch(1).await();
                throw new AssertionError("unreachable");
            } catch (InterruptedException e) {
                interrupted.countDown();
                throw e;
            }
        }

        @Override public String profile(long id) throws InterruptedException { return hang(); }
        @Override public List<String> orders(long id) throws InterruptedException { hang(); return null; }
        @Override public String quoteFrom(String r) throws InterruptedException { return hang(); }
    }

    @Test
    void bothSucceed() throws Exception {
        var backend = new Hanging() {
            @Override public String profile(long id) { return "Ada"; }
            @Override public List<String> orders(long id) { return List.of("o1", "o2"); }
        };
        assertThat(new UserDashboard(backend).load(1)).isEqualTo(new UserDashboard.Dashboard("Ada", List.of("o1", "o2")));
    }

    @Test
    void oneFailureCancelsTheSibling() throws Exception {
        var backend = new Hanging() {
            @Override public String profile(long id) { throw new IllegalStateException("profile svc down"); }
        };
        assertThatThrownBy(() -> new UserDashboard(backend).load(1))
                .isInstanceOf(StructuredTaskScope.FailedException.class)
                .hasRootCauseMessage("profile svc down");
        assertThat(backend.interrupted.await(0, TimeUnit.SECONDS))
                .as("orders() was interrupted before load() returned").isTrue();
    }

    @Test
    void hedgedReadReturnsFirstSuccessAndCancelsLosers() throws Exception {
        var backend = new Hanging() {
            @Override public String quoteFrom(String r) throws InterruptedException {
                return r.equals("eu") ? "42@eu" : hang();
            }
        };
        assertThat(new UserDashboard(backend).fastestQuote(List.of("us", "eu", "ap"), Duration.ofSeconds(5))).isEqualTo("42@eu");
        assertThat(backend.interrupted.await(0, TimeUnit.SECONDS)).isTrue();
    }

    @Test
    void deadlineCancelsEverything() {
        var backend = new Hanging();
        assertThatThrownBy(() -> new UserDashboard(backend).fastestQuote(List.of("us", "eu"), Duration.ofMillis(100)))
                .isInstanceOf(StructuredTaskScope.TimeoutException.class);
    }
}
