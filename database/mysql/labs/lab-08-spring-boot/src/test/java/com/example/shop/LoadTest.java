package com.example.shop;

import com.zaxxer.hikari.HikariDataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import javax.sql.DataSource;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.*;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Topics 56, 62: a small closed-loop load test through HikariCP.
 *   mvn test -Dtest=LoadTest -Dload.threads=64 -Dload.seconds=10
 * Watch how p99 grows once threads exceed the pool size (10): requests queue for a connection.
 */
class LoadTest extends AbstractMySqlIT {

    @Autowired DataSource dataSource;

    @Test
    void pointSelectThroughputAndLatencyPercentiles() throws Exception {
        int threads = Integer.getInteger("load.threads", 8);
        int seconds = Integer.getInteger("load.seconds", 3);
        jdbc.batchUpdate("INSERT INTO customer (email, full_name, country) VALUES (?, ?, 'IN')",
                IntStream.range(0, 1000).mapToObj(i -> new Object[]{"load" + i + "@example.com", "Load " + i}).toList());
        long minId = jdbc.queryForObject("SELECT MIN(id) FROM customer", Long.class);

        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(seconds);
        List<long[]> perThread;
        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            List<Future<long[]>> futures = IntStream.range(0, threads).mapToObj(t -> pool.submit(() -> {
                List<Long> micros = new ArrayList<>();
                ThreadLocalRandom rnd = ThreadLocalRandom.current();
                while (System.nanoTime() < deadline) {
                    long t0 = System.nanoTime();
                    jdbc.queryForObject("SELECT email FROM customer WHERE id = ?", String.class, minId + rnd.nextInt(1000));
                    micros.add((System.nanoTime() - t0) / 1000);
                }
                return micros.stream().mapToLong(Long::longValue).toArray();
            })).toList();
            perThread = new ArrayList<>();
            for (Future<long[]> f : futures) perThread.add(f.get());
        }
        long[] all = perThread.stream().flatMapToLong(Arrays::stream).sorted().toArray();
        System.out.printf("threads=%d pool=%d ops=%d throughput=%.0f/s p50=%dus p95=%dus p99=%dus max=%dus%n",
                threads, ((HikariDataSource) dataSource).getMaximumPoolSize(), all.length, all.length / (double) seconds,
                pct(all, 50), pct(all, 95), pct(all, 99), all[all.length - 1]);
        assertThat(all.length).isPositive();
    }

    static long pct(long[] sorted, int p) {
        return sorted[Math.min(sorted.length - 1, (int) Math.ceil(p / 100.0 * sorted.length) - 1)];
    }
}
