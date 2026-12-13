package com.sysdesign.discovery.registry;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * A service registry in the style of Eureka and Consul: instances register, renew a lease with
 * heartbeats, and are evicted when the lease runs out. Self-preservation stops mass eviction when
 * too many leases expire at once, because that usually means the registry is partitioned, not that
 * the instances died.
 */
public final class ServiceRegistry {

    public enum Status { STARTING, UP, OUT_OF_SERVICE, DOWN }

    public record Instance(String service, String id, String host, int port, Status status) {
        public Instance withStatus(Status s) {
            return new Instance(service, id, host, port, s);
        }
    }

    private record Lease(Instance instance, Instant lastRenewal) {
    }

    private final Clock clock;
    private final Duration leaseDuration;
    private final boolean selfPreservationEnabled;
    /** Eureka stops evicting when more than 15% of leases would expire in one go. */
    private static final double MAX_EXPIRING_SHARE = 0.15;

    private final Map<String, Lease> leases = new ConcurrentHashMap<>();
    private final List<Consumer<String>> watchers = new CopyOnWriteArrayList<>();
    private volatile boolean selfPreservation;
    private long version;

    public ServiceRegistry(Clock clock, Duration leaseDuration, boolean selfPreservationEnabled) {
        this.clock = clock;
        this.leaseDuration = leaseDuration;
        this.selfPreservationEnabled = selfPreservationEnabled;
    }

    public void register(String service, String id, String host, int port, Status status) {
        leases.put(id, new Lease(new Instance(service, id, host, port, status), clock.instant()));
        changed("REGISTER " + id + " " + status);
    }

    /** Returns false if the registry no longer knows the instance; the instance must then re-register. */
    public boolean heartbeat(String id) {
        Lease lease = leases.get(id);
        if (lease == null) {
            return false;
        }
        leases.put(id, new Lease(lease.instance(), clock.instant()));
        return true;
    }

    public void setStatus(String id, Status status) {
        Lease lease = leases.get(id);
        if (lease != null) {
            leases.put(id, new Lease(lease.instance().withStatus(status), lease.lastRenewal()));
            changed("STATUS " + id + " " + status);
        }
    }

    public void deregister(String id) {
        if (leases.remove(id) != null) {
            changed("DEREGISTER " + id);
        }
    }

    /** Run periodically (Eureka: every 60 s). Returns the ids evicted. */
    public List<String> evictExpired() {
        Instant cutoff = clock.instant().minus(leaseDuration);
        List<String> expired = leases.values().stream()
                .filter(l -> l.lastRenewal().isBefore(cutoff))
                .map(l -> l.instance().id()).toList();
        selfPreservation = selfPreservationEnabled && !leases.isEmpty()
                && expired.size() > MAX_EXPIRING_SHARE * leases.size() && expired.size() > 1;
        if (selfPreservation) {
            changed("SELF-PRESERVATION: keeping " + expired.size() + " expired of " + leases.size());
            return List.of();
        }
        expired.forEach(id -> {
            leases.remove(id);
            changed("EVICT " + id);
        });
        return expired;
    }

    /** What clients get: only instances that are UP. */
    public List<Instance> instances(String service) {
        return leases.values().stream().map(Lease::instance)
                .filter(i -> i.service().equals(service) && i.status() == Status.UP)
                .sorted(Comparator.comparing(Instance::id)).toList();
    }

    public List<Instance> allInstances() {
        return new ArrayList<>(leases.values().stream().map(Lease::instance).sorted(Comparator.comparing(Instance::id)).toList());
    }

    public boolean inSelfPreservation() {
        return selfPreservation;
    }

    /** Increments on every change; clients compare it to skip refetching an unchanged registry (Eureka delta, Consul index). */
    public synchronized long version() {
        return version;
    }

    public void watch(Consumer<String> watcher) {
        watchers.add(watcher);
    }

    private synchronized void changed(String event) {
        version++;
        watchers.forEach(w -> w.accept(event));
    }
}
