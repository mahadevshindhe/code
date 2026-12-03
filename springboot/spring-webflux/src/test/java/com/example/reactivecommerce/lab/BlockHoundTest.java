package com.example.reactivecommerce.lab;

import java.time.Duration;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import reactor.blockhound.BlockHound;
import reactor.blockhound.BlockingOperationError;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import reactor.test.StepVerifier;

/**
 * BlockHound on JDK 26 (ADR-009 spike). BlockHound marks Reactor's non-blocking threads
 * (parallel, Netty event loops) and fails any blocking JDK call made on them. Blocking on
 * boundedElastic is allowed: that is where blocking work is meant to be isolated.
 *
 * <p>Needs {@code -XX:+AllowRedefinitionToAddDeleteMethods} (set in the surefire argLine).
 * {@code install()} is global to the test JVM, so later tests in the same fork are checked too.
 */
class BlockHoundTest {

    @BeforeAll
    static void install() {
        BlockHound.install();
    }

    @Test
    void detectsBlockingCallOnNonBlockingThread() {
        Mono<String> blockingOnParallel = Mono.fromCallable(BlockHoundTest::slowLegacyCall)
                .subscribeOn(Schedulers.parallel());

        StepVerifier.create(blockingOnParallel)
                .expectErrorSatisfies(error -> org.assertj.core.api.Assertions.assertThat(error)
                        .isInstanceOf(BlockingOperationError.class)
                        .hasMessageContaining("Thread.sleep"))
                .verify(Duration.ofSeconds(5));
    }

    @Test
    void allowsBlockingCallIsolatedOnBoundedElastic() {
        Mono<String> isolated = Mono.fromCallable(BlockHoundTest::slowLegacyCall)
                .subscribeOn(Schedulers.boundedElastic());

        StepVerifier.create(isolated)
                .expectNext("legacy-result")
                .verifyComplete();
    }

    private static String slowLegacyCall() throws InterruptedException {
        Thread.sleep(10); // stands in for a blocking JDBC/SDK/file call
        return "legacy-result";
    }
}
