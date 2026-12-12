package com.sysdesign.estimation;

/**
 * Unit helpers for estimation. Uses powers of 10 (1 KB = 1,000 bytes), which is
 * what estimates use: 2^10 = 1,024 ≈ 10^3 and the 2.4% error doesn't matter at this precision.
 */
public final class Units {

    public static final long KB = 1_000L;
    public static final long MB = 1_000_000L;
    public static final long GB = 1_000_000_000L;
    public static final long TB = 1_000_000_000_000L;
    public static final double PB = 1e15;

    public static final long SECONDS_PER_DAY = 86_400L;       // round to 10^5 in your head
    public static final long DAYS_PER_YEAR = 365L;

    private Units() {}

    public static String bytes(double b) {
        String[] units = {"B", "KB", "MB", "GB", "TB", "PB", "EB"};
        int i = 0;
        while (b >= 1000 && i < units.length - 1) {
            b /= 1000;
            i++;
        }
        return (b >= 100 || i == 0 ? "%.0f %s" : "%.1f %s").formatted(b, units[i]);
    }

    /** Bytes per second as network bandwidth in bits per second. */
    public static String bandwidth(double bytesPerSecond) {
        double bits = bytesPerSecond * 8;
        String[] units = {"bps", "Kbps", "Mbps", "Gbps", "Tbps"};
        int i = 0;
        while (bits >= 1000 && i < units.length - 1) {
            bits /= 1000;
            i++;
        }
        return (bits >= 100 || i == 0 ? "%.0f %s" : "%.1f %s").formatted(bits, units[i]);
    }

    public static String count(double n) {
        if (n >= 1e12) return "%.1f T".formatted(n / 1e12);
        if (n >= 1e9) return "%.1f B".formatted(n / 1e9);
        if (n >= 1e6) return "%.1f M".formatted(n / 1e6);
        if (n >= 1e3) return "%.1f K".formatted(n / 1e3);
        return "%.0f".formatted(n);
    }
}
