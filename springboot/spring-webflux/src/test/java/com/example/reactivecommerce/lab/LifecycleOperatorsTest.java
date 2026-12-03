package com.example.reactivecommerce.lab;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.Test;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import reactor.test.StepVerifier;

/**
 * Execution and lifecycle operators.
 * <ul>
 *   <li><b>subscribeOn</b>: the thread on which the <i>subscription</i>, and thus the source,
 *       runs. Its position in the chain does not matter, and only the first one (closest to the
 *       source) has effect. Use it to move a blocking source onto boundedElastic.</li>
 *   <li><b>publishOn</b>: switches the thread for every operator <i>below</i> it.</li>
 *   <li><b>doOn*</b>: side effects for logging and metrics. Do not put business logic in them.</li>
 *   <li><b>doFinally</b>: runs once after complete, error or cancel. Used for resource cleanup.</li>
 *   <li><b>checkpoint</b>: adds an assembly marker to error traces at low cost (unlike the global
 *       {@code Hooks.onOperatorDebug()}, which is too expensive for production).</li>
 *   <li><b>contextWrite</b>: writes the subscriber Context. It propagates <i>upstream</i>, so
 *       write it at the bottom of the chain and read it above.</li>
 * </ul>
 */
class LifecycleOperatorsTest {

    @Test
    void lifecycleHooksFireInSignalOrder() {
        List<String> events = new CopyOnWriteArrayList<>();
        Flux<Integer> flux = Flux.just(1, 2)
                .doOnSubscribe(_ -> events.add("subscribe"))
                .doOnNext(i -> events.add("next " + i))
                .doOnComplete(() -> events.add("complete"))
                .doFinally(signal -> events.add("finally " + signal));

        StepVerifier.create(flux).expectNext(1, 2).verifyComplete();
        assertThat(events).containsExactly("subscribe", "next 1", "next 2", "complete", "finally onComplete");
    }

    @Test
    void subscribeOnMovesTheSourceAndPublishOnMovesWhatFollows() {
        List<String> threads = new CopyOnWriteArrayList<>();
        Flux<String> pipeline = Flux.range(1, 1)
                .map(_ -> {
                    threads.add("source:" + Thread.currentThread().getName());
                    return "row";
                })
                .publishOn(Schedulers.parallel())
                .map(v -> {
                    threads.add("after publishOn:" + Thread.currentThread().getName());
                    return v;
                })
                .subscribeOn(Schedulers.boundedElastic()); // written last, still applies to the source

        StepVerifier.create(pipeline).expectNext("row").verifyComplete();
        assertThat(threads.get(0)).startsWith("source:boundedElastic-");
        assertThat(threads.get(1)).startsWith("after publishOn:parallel-");
    }

    /**
     * Gotcha (assembly-time optimisation): publishOn placed directly on a Callable source
     * (fromCallable, just) is rewritten to subscribeOn. The callable itself then runs on the
     * publishOn scheduler, which overrides the outer subscribeOn. To isolate a blocking call,
     * write {@code fromCallable(...).subscribeOn(boundedElastic())} explicitly.
     */
    @Test
    void publishOnDirectlyOnACallableSourceBehavesLikeSubscribeOn() {
        List<String> threads = new CopyOnWriteArrayList<>();
        Mono<String> pipeline = Mono.fromCallable(() -> {
                    threads.add(Thread.currentThread().getName());
                    return "row";
                })
                .publishOn(Schedulers.parallel())
                .subscribeOn(Schedulers.boundedElastic());

        StepVerifier.create(pipeline).expectNext("row").verifyComplete();
        assertThat(threads.getFirst()).startsWith("parallel-"); // not boundedElastic
    }

    @Test
    void checkpointLabelsTheFailingAssembly() {
        Mono<Object> failing = Mono.error(new IllegalStateException("boom")).checkpoint("inventory reservation");
        StepVerifier.create(failing)
                .expectErrorSatisfies(e -> assertThat(e.getSuppressed())
                        .anySatisfy(s -> assertThat(s.getMessage()).contains("inventory reservation")))
                .verify();
    }

    @Test
    void contextFlowsUpstreamFromWhereItIsWritten() {
        Mono<String> greeting = Mono.deferContextual(ctx -> Mono.just("tenant=" + ctx.getOrDefault("tenant", "none")));

        StepVerifier.create(greeting.contextWrite(ctx -> ctx.put("tenant", "acme"))).expectNext("tenant=acme").verifyComplete();
        StepVerifier.create(greeting).expectNext("tenant=none").verifyComplete();

        // Written ABOVE the read, so not visible to it: a common mistake
        Mono<String> wrongOrder = Mono.just("x").contextWrite(ctx -> ctx.put("tenant", "acme"))
                .flatMap(_ -> greeting);
        StepVerifier.create(wrongOrder).expectNext("tenant=none").verifyComplete();
    }
}
