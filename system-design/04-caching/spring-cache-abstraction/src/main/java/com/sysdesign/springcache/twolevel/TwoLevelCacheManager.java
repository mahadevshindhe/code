package com.sysdesign.springcache.twolevel;

import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Ticker;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.caffeine.CaffeineCache;

import java.time.Duration;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * A CacheManager per application instance. The remote side is any Spring CacheManager shared by all
 * instances; in production that is a RedisCacheManager.
 */
public final class TwoLevelCacheManager implements CacheManager {

    private final String instance;
    private final Function<String, Cache> remoteCaches;
    private final InvalidationBus bus;
    private final Duration localTtl;
    private final Ticker ticker;
    private final Map<String, TwoLevelCache> caches = new ConcurrentHashMap<>();

    public TwoLevelCacheManager(String instance, CacheManager remote, InvalidationBus bus, Duration localTtl, Ticker ticker) {
        this.instance = instance;
        this.remoteCaches = remote::getCache;
        this.bus = bus;
        this.localTtl = localTtl;
        this.ticker = ticker;
        bus.subscribe(m -> {
            if (!m.origin().equals(instance)) {
                TwoLevelCache c = caches.get(m.cache());
                if (c != null) {
                    c.invalidateLocal(m.key());
                }
            }
        });
    }

    @Override
    public Cache getCache(String name) {
        return caches.computeIfAbsent(name, n -> new TwoLevelCache(instance,
                new CaffeineCache(n, Caffeine.newBuilder().maximumSize(10_000).expireAfterWrite(localTtl).ticker(ticker).build()),
                remoteCaches.apply(n), bus));
    }

    @Override
    public Collection<String> getCacheNames() {
        return List.copyOf(caches.keySet());
    }
}
