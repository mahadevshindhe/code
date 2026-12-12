package com.sysdesign.dns.jvm;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.security.Security;
import java.util.Arrays;
import java.util.List;

/**
 * The JVM keeps its own DNS cache on top of the OS. If it caches too long, your service keeps
 * calling a failed-over database or an old load balancer IP.
 */
public final class JvmDnsCache {

    private JvmDnsCache() {
    }

    /** Positive cache TTL in seconds; unset means the JDK default (30 s without a security manager). */
    public static String positiveTtl() {
        return valueOrDefault(Security.getProperty("networkaddress.cache.ttl"), "unset (JDK default: 30 s)");
    }

    /** How long failed lookups are cached. */
    public static String negativeTtl() {
        return valueOrDefault(Security.getProperty("networkaddress.cache.negative.ttl"), "unset (JDK default: 10 s)");
    }

    /** Must be called before the first lookup: the JDK reads the value once. */
    public static void setPositiveTtl(int seconds) {
        Security.setProperty("networkaddress.cache.ttl", Integer.toString(seconds));
    }

    public static List<String> resolve(String host) throws UnknownHostException {
        return Arrays.stream(InetAddress.getAllByName(host)).map(InetAddress::getHostAddress).toList();
    }

    private static String valueOrDefault(String value, String fallback) {
        return value == null ? fallback : value + " s";
    }
}
