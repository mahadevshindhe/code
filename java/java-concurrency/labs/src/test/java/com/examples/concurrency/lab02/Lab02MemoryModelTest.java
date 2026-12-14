package com.examples.concurrency.lab02;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@Timeout(15)
class Lab02MemoryModelTest {

    @Test
    void volatileFlagStopsTheLoop() throws Exception {
        StopFlag flag = new StopFlag();
        Thread worker = Thread.ofPlatform().start(flag::runLoop);
        Thread.sleep(200);       // let the JIT compile the hot loop
        flag.stop();
        worker.join(5_000);
        assertThat(worker.isAlive()).as("worker saw the stop flag").isFalse();
        assertThat(flag.iterations()).isPositive();   // visible because join() is a happens-before edge
    }

    @Test
    void configIsDeeplyImmutable() {
        Map<String, String> headers = new HashMap<>(Map.of("a", "1"));
        Config c = new Config("http://x", 100, headers);
        headers.put("b", "2");                         // caller mutates its own map afterwards
        assertThat(c.headers()).containsOnlyKeys("a");
        assertThatThrownBy(() -> c.headers().put("z", "9")).isInstanceOf(UnsupportedOperationException.class);
        assertThat(c.withTimeout(5).timeoutMillis()).isEqualTo(5);
        assertThat(c.timeoutMillis()).isEqualTo(100);
    }

    @Test
    void concurrentUpdatesThroughAtomicReferenceAreNotLost() throws Exception {
        ConfigHolder holder = new ConfigHolder(new Config("http://x", 0, Map.of()));
        int threads = 8, perThread = 1_000;
        CountDownLatch done = new CountDownLatch(threads);
        for (int i = 0; i < threads; i++) {
            Thread.ofPlatform().start(() -> {
                for (int j = 0; j < perThread; j++) {
                    holder.update(c -> c.withTimeout(c.timeoutMillis() + 1));
                }
                done.countDown();
            });
        }
        done.await();
        assertThat(holder.get().timeoutMillis()).isEqualTo(threads * perThread);
    }

    @Test
    void lazySingletonsAreCreatedExactlyOnceUnderContention() throws Exception {
        int n = 32;
        CyclicBarrier gate = new CyclicBarrier(n);
        try (ExecutorService pool = Executors.newFixedThreadPool(n)) {
            List<Future<List<LazySingletons.Service>>> fs = IntStream.range(0, n)
                    .mapToObj(i -> pool.submit(() -> {
                        gate.await();
                        return List.of(LazySingletons.holderInstance(), LazySingletons.dclInstance());
                    }))
                    .toList();
            for (var f : fs) {
                List<LazySingletons.Service> pair = f.get();
                assertThat(pair.get(0)).isSameAs(LazySingletons.holderInstance());
                assertThat(pair.get(1)).isSameAs(LazySingletons.dclInstance());
            }
        }
        assertThat(LazySingletons.CREATED.get()).isEqualTo(2);
    }
}
