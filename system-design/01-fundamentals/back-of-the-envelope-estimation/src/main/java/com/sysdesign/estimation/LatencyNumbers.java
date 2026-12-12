package com.sysdesign.estimation;

/**
 * "Latency numbers every programmer should know" (Jeff Dean / Peter Norvig), rounded,
 * with modern hardware values. The ratios matter more than the exact figures.
 */
public enum LatencyNumbers {

    L1_CACHE_REFERENCE("L1 cache reference", 1),
    BRANCH_MISPREDICT("Branch mispredict", 3),
    L2_CACHE_REFERENCE("L2 cache reference", 4),
    MUTEX_LOCK_UNLOCK("Mutex lock/unlock (uncontended)", 17),
    MAIN_MEMORY_REFERENCE("Main memory reference", 100),
    COMPRESS_1KB("Compress 1 KB (Snappy/LZ4)", 2_000),
    READ_1MB_MEMORY("Read 1 MB sequentially from memory", 10_000),
    SSD_RANDOM_READ("SSD random read (NVMe)", 20_000),
    ROUND_TRIP_SAME_DC("Round trip within same datacenter", 500_000),
    READ_1MB_SSD("Read 1 MB sequentially from SSD", 250_000),
    REDIS_GET("Redis GET over the network (same DC)", 500_000),
    DB_INDEXED_QUERY("Simple indexed DB query (same DC)", 2_000_000),
    HDD_SEEK("Disk seek (HDD)", 10_000_000),
    READ_1MB_HDD("Read 1 MB sequentially from HDD", 5_000_000),
    ROUND_TRIP_CROSS_AZ("Round trip across availability zones", 1_500_000),
    ROUND_TRIP_CROSS_CONTINENT("Round trip India <-> Europe/US", 150_000_000);

    private final String description;
    private final long nanos;

    LatencyNumbers(String description, long nanos) {
        this.description = description;
        this.nanos = nanos;
    }

    public String description() { return description; }
    public long nanos() { return nanos; }

    public String human() {
        if (nanos >= 1_000_000) return "%.1f ms".formatted(nanos / 1e6);
        if (nanos >= 1_000) return "%.0f us".formatted(nanos / 1e3);
        return nanos + " ns";
    }
}
