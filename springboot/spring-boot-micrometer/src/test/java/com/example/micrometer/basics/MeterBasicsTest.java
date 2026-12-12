package com.example.micrometer.basics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.DistributionSummary;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tags;
import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.composite.CompositeMeterRegistry;
import io.micrometer.core.instrument.config.MeterFilter;
import io.micrometer.core.instrument.distribution.HistogramSnapshot;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Learning tests: plain Micrometer, no Spring. Each test is one concept from docs/02-meter-types.md.
 */
class MeterBasicsTest {

    private final MeterRegistry registry = new SimpleMeterRegistry();

    @Test
    void sameNameAndTagsReturnTheSameMeter() {
        Counter a = registry.counter("http.calls", "status", "200");
        Counter b = registry.counter("http.calls", "status", "200");
        Counter c = registry.counter("http.calls", "status", "500");

        assertThat(a).isSameAs(b);  // meter identity = name + tags
        assertThat(a).isNotSameAs(c); // every new tag value = a new time series
    }

    @Test
    void counterOnlyGoesUp() {
        Counter counter = Counter.builder("jobs.completed").baseUnit("jobs").register(registry);
        counter.increment();
        counter.increment(2);

        assertThat(counter.count()).isEqualTo(3.0);
    }

    @Test
    void gaugeSamplesStateAtReadTime() {
        List<String> queue = new ArrayList<>();
        Gauge gauge = Gauge.builder("queue.size", queue, List::size).register(registry);

        queue.add("a");
        queue.add("b");

        assertThat(gauge.value()).isEqualTo(2.0); // nobody "set" 2: it was read from the list
    }

    @Test
    void gaugeReturnsTheObservedObjectSoYouCanKeepAStrongReference() {
        AtomicInteger connections = registry.gauge("pool.active", Tags.empty(), new AtomicInteger());
        connections.set(7);

        assertThat(registry.get("pool.active").gauge().value()).isEqualTo(7.0);
    }

    @Test
    void timerRecordsCountTotalAndMax() {
        Timer timer = Timer.builder("db.query").register(registry);
        timer.record(Duration.ofMillis(10));
        timer.record(Duration.ofMillis(30));
        String result = timer.record(() -> "wrapped code is timed too");

        assertThat(result).isNotNull();
        assertThat(timer.count()).isEqualTo(3);
        assertThat(timer.totalTime(TimeUnit.MILLISECONDS)).isGreaterThanOrEqualTo(40);
        assertThat(timer.max(TimeUnit.MILLISECONDS)).isGreaterThanOrEqualTo(30);
    }

    @Test
    void timerSampleSplitsStartAndStopAndAddsTagsKnownOnlyAtTheEnd() {
        Timer.Sample sample = Timer.start(registry);
        String outcome = "success"; // decided after the work ran
        sample.stop(registry.timer("checkout", "outcome", outcome));

        assertThat(registry.get("checkout").tag("outcome", "success").timer().count()).isEqualTo(1);
    }

    @Test
    void distributionSummaryWithSloBuckets() {
        DistributionSummary payload = DistributionSummary.builder("http.payload")
                .baseUnit("bytes")
                .serviceLevelObjectives(1_000, 10_000)
                .register(registry);
        payload.record(500);
        payload.record(5_000);
        payload.record(50_000);

        HistogramSnapshot snapshot = payload.takeSnapshot();
        assertThat(snapshot.histogramCounts()[0].count()).isEqualTo(1); // <= 1 KB
        assertThat(snapshot.histogramCounts()[1].count()).isEqualTo(2); // <= 10 KB (cumulative)
        assertThat(payload.mean()).isEqualTo(55_500 / 3.0);
    }

    @Test
    void meterFiltersRenameDenyAndAddCommonTags() {
        MeterRegistry filtered = new SimpleMeterRegistry();
        filtered.config()
                .meterFilter(MeterFilter.commonTags(Tags.of("region", "eu-west-1")))
                .meterFilter(MeterFilter.denyNameStartsWith("debug"))
                .meterFilter(MeterFilter.renameTag("legacy", "svc", "service"));

        filtered.counter("debug.only").increment();
        filtered.counter("legacy.calls", "svc", "billing").increment();

        assertThat(filtered.find("debug.only").counter()).isNull(); // denied: a no-op meter
        assertThat(filtered.get("legacy.calls").tags("service", "billing", "region", "eu-west-1").counter().count())
                .isEqualTo(1);
    }

    @Test
    void cardinalityLimitDropsNewTagValuesOnceTheCapIsReached() {
        MeterRegistry guarded = new SimpleMeterRegistry();
        guarded.config().meterFilter(MeterFilter.maximumAllowableTags("api", "user", 2, MeterFilter.deny()));

        for (int i = 0; i < 100; i++) {
            guarded.counter("api.calls", "user", "user-" + i).increment(); // anti-pattern: user id as tag
        }

        assertThat(guarded.find("api.calls").counters()).hasSize(2); // 98 series never created
    }

    @Test
    void compositeRegistryFansOutToEveryChildRegistry() {
        SimpleMeterRegistry prometheusLike = new SimpleMeterRegistry();
        SimpleMeterRegistry datadogLike = new SimpleMeterRegistry();
        CompositeMeterRegistry composite = new CompositeMeterRegistry();
        composite.add(prometheusLike).add(datadogLike);

        composite.counter("logins").increment();

        assertThat(prometheusLike.get("logins").counter().count()).isEqualTo(1);
        assertThat(datadogLike.get("logins").counter().count()).isEqualTo(1);
    }
}
