package com.example.reactivecommerce.lab;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.reactivestreams.Subscription;

import reactor.core.publisher.BaseSubscriber;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.publisher.SignalType;
import reactor.core.publisher.Sinks;
import reactor.test.StepVerifier;

/**
 * The Reactive Streams contract that every Reactor operator implements. It has four interfaces:
 * <ul>
 *   <li>{@code Publisher.subscribe(Subscriber)}: the only way to start anything</li>
 *   <li>{@code Subscriber.onSubscribe / onNext / onError / onComplete}: the signals</li>
 *   <li>{@code Subscription.request(n) / cancel()}: demand and cancellation, flowing upstream</li>
 *   <li>{@code Processor}: both at once. In Reactor it is superseded by {@link Sinks}</li>
 * </ul>
 * Grammar: {@code onSubscribe onNext* (onError | onComplete)?}. At most n onNext calls for n requested.
 *
 * <p>Tests may call {@code subscribe()} and {@code block*()}; application code must not.
 */
class ReactiveStreamsFundamentalsTest {

    @Test
    void assemblyIsLazyAndColdPublishersRerunPerSubscriber() {
        AtomicInteger dbCalls = new AtomicInteger();
        Mono<Integer> query = Mono.fromCallable(dbCalls::incrementAndGet); // assembly: builds a recipe only

        assertThat(dbCalls).hasValue(0); // nothing ran: no subscriber yet

        StepVerifier.create(query).expectNext(1).verifyComplete();
        StepVerifier.create(query).expectNext(2).verifyComplete(); // cold: each subscription runs it again
    }

    @Test
    void justIsEagerWhileDeferIsLazy() {
        AtomicInteger evaluations = new AtomicInteger();
        Mono<Integer> eager = Mono.just(evaluations.incrementAndGet());   // argument evaluated right now
        Mono<Integer> lazy = Mono.defer(() -> Mono.just(evaluations.incrementAndGet()));

        assertThat(evaluations).hasValue(1);
        StepVerifier.create(eager).expectNext(1).verifyComplete();
        StepVerifier.create(eager).expectNext(1).verifyComplete(); // same captured value every time
        StepVerifier.create(lazy).expectNext(2).verifyComplete();
        StepVerifier.create(lazy).expectNext(3).verifyComplete();
    }

    @Test
    void operatorsReturnNewPublishersSoIgnoringTheResultIsABug() {
        Flux<Integer> prices = Flux.just(1, 2, 3);
        prices.map(p -> p * 10); // anti-pattern: the new Flux is discarded, prices is unchanged

        StepVerifier.create(prices).expectNext(1, 2, 3).verifyComplete();
        StepVerifier.create(prices.map(p -> p * 10)).expectNext(10, 20, 30).verifyComplete();
    }

    @Test
    void subscriberDrivesEmissionThroughDemandAndCancellation() {
        List<String> trace = new CopyOnWriteArrayList<>();

        Flux.range(1, 1_000)
                .doOnRequest(n -> trace.add("request(" + n + ")"))
                .subscribe(new BaseSubscriber<Integer>() {
                    @Override
                    protected void hookOnSubscribe(Subscription subscription) {
                        trace.add("onSubscribe");
                        request(2); // no request, no data: the publisher may not push
                    }

                    @Override
                    protected void hookOnNext(Integer value) {
                        trace.add("onNext(" + value + ")");
                        if (value == 2) {
                            request(1);
                        } else if (value == 3) {
                            cancel(); // e.g. the HTTP client disconnected
                        }
                    }

                    @Override
                    protected void hookOnCancel() {
                        trace.add("cancel");
                    }
                });

        assertThat(trace).containsExactly(
                "onSubscribe", "request(2)", "onNext(1)", "onNext(2)", "request(1)", "onNext(3)", "cancel");
    }

    @Test
    void stepVerifierCanControlDemandExplicitly() {
        StepVerifier.create(Flux.range(1, 100), 0) // subscribe with zero demand
                .expectSubscription()
                .expectNoEvent(Duration.ofMillis(10)) // nothing arrives without a request
                .thenRequest(2)
                .expectNext(1, 2)
                .thenCancel()
                .verify();
    }

    @Test
    void errorAndCompleteAreTerminalSignals() {
        Flux<Integer> flux = Flux.just(1, 2)
                .concatWith(Mono.error(new IllegalStateException("payment gateway down")))
                .concatWith(Flux.just(3)); // never emitted: nothing follows a terminal signal

        StepVerifier.create(flux)
                .expectNext(1, 2)
                .expectErrorMessage("payment gateway down")
                .verify();
    }

    @Test
    void cancellationRunsCleanupHooks() {
        List<SignalType> finalSignals = new CopyOnWriteArrayList<>();

        StepVerifier.withVirtualTime(() -> Flux.interval(Duration.ofSeconds(1))
                        .doFinally(finalSignals::add)) // release connections, files, subscriptions here
                .thenAwait(Duration.ofSeconds(3))
                .expectNextCount(3)
                .thenCancel()
                .verify();

        assertThat(finalSignals).containsExactly(SignalType.CANCEL);
    }

    @Test
    void hotPublisherSharesOneLiveSourceAndLateSubscribersMissEarlierEvents() {
        Sinks.Many<String> priceFeed = Sinks.many().multicast().directBestEffort(); // hot
        List<String> early = new CopyOnWriteArrayList<>();
        List<String> late = new CopyOnWriteArrayList<>();

        priceFeed.asFlux().subscribe(early::add);
        priceFeed.tryEmitNext("A:100");
        priceFeed.asFlux().subscribe(late::add);
        priceFeed.tryEmitNext("A:101");

        assertThat(early).containsExactly("A:100", "A:101");
        assertThat(late).containsExactly("A:101");
    }

    @Test
    void shareTurnsAColdSourceHotWhileReplayCachesForLateSubscribers() {
        AtomicInteger upstreamSubscriptions = new AtomicInteger();
        Flux<Integer> cold = Flux.range(1, 3).doOnSubscribe(_ -> upstreamSubscriptions.incrementAndGet());

        Flux<Integer> cached = cold.cache(); // replays everything to every subscriber; one upstream run
        StepVerifier.create(cached).expectNext(1, 2, 3).verifyComplete();
        StepVerifier.create(cached).expectNext(1, 2, 3).verifyComplete();

        assertThat(upstreamSubscriptions).hasValue(1);
    }
}
