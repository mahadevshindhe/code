package com.examples.concurrency.lab08;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@Timeout(30)
class Lab08VirtualThreadsTest {

    @Test
    void tenThousandBlockingTasksButNeverMoreThanTenDbCalls() throws Exception {
        AtomicInteger active = new AtomicInteger();
        AtomicInteger peak = new AtomicInteger();
        InventoryClient db = sku -> {
            peak.accumulateAndGet(active.incrementAndGet(), Math::max);
            try {
                Thread.sleep(5);                       // a blocking call: unmounts the virtual thread
                return 1;
            } finally {
                active.decrementAndGet();
            }
        };
        var fanOut = new VirtualThreadFanOut(db, 10);
        List<String> skus = IntStream.range(0, 10_000).mapToObj(i -> "sku-" + i).toList();

        assertThat(fanOut.totalStock(skus)).isEqualTo(10_000);
        assertThat(peak.get()).isLessThanOrEqualTo(10);
    }

    @Test
    void virtualThreadsAreCheapToCreate() throws Exception {
        List<Thread> threads = IntStream.range(0, 100_000)
                .mapToObj(i -> Thread.ofVirtual().unstarted(() -> { }))
                .toList();
        threads.forEach(Thread::start);
        for (Thread t : threads) t.join();
        assertThat(threads.getFirst().isVirtual()).isTrue();
        assertThat(threads.getFirst().isDaemon()).isTrue();     // virtual threads are always daemon
    }

    @Test
    void scopedValueIsBoundOnlyInsideItsScope() throws Exception {
        assertThat(RequestContext.currentTenant()).isEqualTo("none");
        String inside = RequestContext.runAs("acme", () ->
                RequestContext.runAs("nested", RequestContext::currentTenant) + "/" + RequestContext.currentTenant());
        assertThat(inside).isEqualTo("nested/acme");             // rebinding is scoped too
        assertThat(RequestContext.currentTenant()).isEqualTo("none");
    }
}
