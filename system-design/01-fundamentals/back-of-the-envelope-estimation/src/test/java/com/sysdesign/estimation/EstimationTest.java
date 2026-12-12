package com.sysdesign.estimation;

import com.sysdesign.estimation.CapacityEstimator.Inputs;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class EstimationTest {

    @Test
    void urlShortenerEstimate() {
        var e = CapacityEstimator.estimate(EstimationDemo.URL_SHORTENER);
        // 100M writes/day, 1B reads/day
        assertEquals(1_157, e.avgWriteQps(), 1);
        assertEquals(11_574, e.avgReadQps(), 1);
        assertEquals(34_722, e.peakReadQps(), 1);
        assertEquals(10, e.readWriteRatio(), 1e-9);
        assertEquals(50e9, e.storagePerDayBytes(), 1);                 // 100M x 500 B
        assertEquals(50e9 * 365 * 5 * 3, e.totalStorageBytes(), 1);    // ≈ 274 TB
        assertEquals(100e9, e.cacheBytes(), 1);                        // 20% of 1B x 500 B
        assertEquals(32, e.appServers());                              // 38.2K peak / (2,000 x 0.6)
    }

    @Test
    void photoSharingEgressNeedsACdn() {
        var e = CapacityEstimator.estimate(EstimationDemo.PHOTO_SHARING);
        assertEquals(20e12, e.storagePerDayBytes(), 1);                // 10M photos x 2 MB = 20 TB/day
        assertTrue(e.egressBytesPerSec() * 8 > 25e9, "over 25 Gbps average egress");
    }

    @Test
    void inputsAreValidated() {
        assertThrows(IllegalArgumentException.class, () -> new Inputs(0, 1, 1, 1, 1, 1, 3, 3, 100, 0.6, 0.2));
        assertThrows(IllegalArgumentException.class, () -> new Inputs(1, 1, 1, 1, 1, 1, 3, 0.5, 100, 0.6, 0.2));
        assertThrows(IllegalArgumentException.class, () -> new Inputs(1, 1, 1, 1, 1, 1, 3, 3, 100, 1.5, 0.2));
    }

    @Test
    void unitFormatting() {
        assertEquals("500 B", Units.bytes(500));
        assertEquals("1.5 KB", Units.bytes(1_500));
        assertEquals("274 TB", Units.bytes(273.75e12));
        assertEquals("80.0 Mbps", Units.bandwidth(10e6));
        assertEquals("1.2 K", Units.count(1_157));
        assertEquals("100.0 M", Units.count(1e8));
    }

    @Test
    void latencyNumbersKeepTheirOrdersOfMagnitude() {
        assertTrue(LatencyNumbers.MAIN_MEMORY_REFERENCE.nanos() > 10 * LatencyNumbers.L1_CACHE_REFERENCE.nanos());
        assertTrue(LatencyNumbers.ROUND_TRIP_SAME_DC.nanos() > 10 * LatencyNumbers.SSD_RANDOM_READ.nanos());
        assertTrue(LatencyNumbers.ROUND_TRIP_CROSS_CONTINENT.nanos() > 100 * LatencyNumbers.ROUND_TRIP_SAME_DC.nanos());
        assertEquals("150.0 ms", LatencyNumbers.ROUND_TRIP_CROSS_CONTINENT.human());
    }
}
