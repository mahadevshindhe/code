package com.sysdesign.dns.ttl;

import java.time.Duration;

/** The TTL dial: short TTLs fail over fast but multiply query load; long TTLs do the opposite. */
public final class TtlTradeoff {

    private TtlTradeoff() {
    }

    /** Each resolver that keeps a hot name cached re-asks the authoritative server once per TTL. */
    public static double authoritativeQps(long activeResolvers, Duration ttl) {
        return (double) activeResolvers / ttl.toSeconds();
    }

    /** Health check detection + record update + the longest a cached answer can live. */
    public static Duration worstCaseFailover(Duration detection, Duration ttl) {
        return detection.plus(ttl);
    }

    /**
     * Share of clients still sent to the old address some time after the record changed, assuming
     * cached entries' ages are spread evenly over the TTL, plus clients that ignore TTLs entirely.
     */
    public static double fractionOnOldAddress(Duration sinceChange, Duration ttl, double ttlIgnoringShare) {
        double expiring = Math.max(0, 1 - (double) sinceChange.toMillis() / ttl.toMillis());
        return ttlIgnoringShare + (1 - ttlIgnoringShare) * expiring;
    }
}
