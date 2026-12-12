package com.sysdesign.estimation;

import static com.sysdesign.estimation.Units.DAYS_PER_YEAR;
import static com.sysdesign.estimation.Units.SECONDS_PER_DAY;

/**
 * Turns traffic assumptions into capacity numbers: QPS, storage, bandwidth, cache and servers.
 * The method is the same for every system design problem; only the inputs change.
 */
public final class CapacityEstimator {

    private CapacityEstimator() {}

    /**
     * @param dailyActiveUsers   DAU
     * @param writesPerUserPerDay new objects per user per day (posts, URLs, messages)
     * @param readsPerUserPerDay  reads per user per day (views, redirects, fetches)
     * @param bytesPerWrite       size of one stored object, metadata + payload
     * @param bytesPerRead        response size of one read
     * @param retentionYears      how long data is kept
     * @param replicationFactor   copies of each byte (3 for most databases / object stores)
     * @param peakToAverage       peak traffic / average traffic (2–3 typical, 5–10 for spiky events)
     * @param qpsPerServer        what one app server handles at the target latency (from a load test)
     * @param targetUtilization   keep servers below this at peak (0.6–0.7)
     * @param hotDataFraction     share of daily read volume worth caching (the 80/20 rule → 0.2)
     */
    public record Inputs(long dailyActiveUsers, double writesPerUserPerDay, double readsPerUserPerDay,
                         long bytesPerWrite, long bytesPerRead, int retentionYears, int replicationFactor,
                         double peakToAverage, double qpsPerServer, double targetUtilization,
                         double hotDataFraction) {

        public Inputs {
            if (dailyActiveUsers <= 0 || qpsPerServer <= 0) throw new IllegalArgumentException("DAU and qpsPerServer must be > 0");
            if (targetUtilization <= 0 || targetUtilization > 1) throw new IllegalArgumentException("targetUtilization in (0, 1]");
            if (peakToAverage < 1) throw new IllegalArgumentException("peakToAverage must be >= 1");
            if (replicationFactor < 1) throw new IllegalArgumentException("replicationFactor must be >= 1");
        }
    }

    public record Estimate(double avgWriteQps, double avgReadQps, double peakWriteQps, double peakReadQps,
                           double readWriteRatio, double storagePerDayBytes, double totalStorageBytes,
                           double ingressBytesPerSec, double egressBytesPerSec, double cacheBytes,
                           int appServers, double objectsStored) {

        public String report(String title) {
            return """
                    --- %s ---
                    Write QPS   : avg %s, peak %s
                    Read QPS    : avg %s, peak %s   (read:write = %.0f:1)
                    Storage     : %s/day, %s total incl. replication (%s objects)
                    Bandwidth   : in %s, out %s (average)
                    Cache       : %s for the hot set of one day's reads
                    App servers : %d at peak (incl. headroom, before N+1)
                    """.formatted(title,
                    Units.count(avgWriteQps), Units.count(peakWriteQps),
                    Units.count(avgReadQps), Units.count(peakReadQps), readWriteRatio,
                    Units.bytes(storagePerDayBytes), Units.bytes(totalStorageBytes), Units.count(objectsStored),
                    Units.bandwidth(ingressBytesPerSec), Units.bandwidth(egressBytesPerSec),
                    Units.bytes(cacheBytes), appServers);
        }
    }

    public static Estimate estimate(Inputs in) {
        double writesPerDay = in.dailyActiveUsers() * in.writesPerUserPerDay();
        double readsPerDay = in.dailyActiveUsers() * in.readsPerUserPerDay();

        double avgWriteQps = writesPerDay / SECONDS_PER_DAY;
        double avgReadQps = readsPerDay / SECONDS_PER_DAY;
        double peakWriteQps = avgWriteQps * in.peakToAverage();
        double peakReadQps = avgReadQps * in.peakToAverage();

        double storagePerDay = writesPerDay * in.bytesPerWrite();
        double objects = writesPerDay * DAYS_PER_YEAR * in.retentionYears();
        double totalStorage = storagePerDay * DAYS_PER_YEAR * in.retentionYears() * in.replicationFactor();

        double ingress = avgWriteQps * in.bytesPerWrite();
        double egress = avgReadQps * in.bytesPerRead();

        double cache = readsPerDay * in.bytesPerRead() * in.hotDataFraction();

        double peakQps = peakWriteQps + peakReadQps;
        int servers = (int) Math.ceil(peakQps / (in.qpsPerServer() * in.targetUtilization()));

        return new Estimate(avgWriteQps, avgReadQps, peakWriteQps, peakReadQps,
                writesPerDay == 0 ? Double.POSITIVE_INFINITY : readsPerDay / writesPerDay,
                storagePerDay, totalStorage, ingress, egress, cache, Math.max(1, servers), objects);
    }
}
