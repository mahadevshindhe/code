package com.sysdesign.springcache.twolevel;

import org.springframework.cache.Cache;

import java.util.concurrent.Callable;

/**
 * L1 = Caffeine inside this JVM (~100 ns), L2 = the shared remote cache (Redis, ~0.5 ms). Reads try L1,
 * then L2 (and copy into L1), then the database. Writes go to both and tell other instances to drop L1.
 */
public final class TwoLevelCache implements Cache {

    private final String instance;
    private final Cache local;
    private final Cache remote;
    private final InvalidationBus bus;

    public TwoLevelCache(String instance, Cache local, Cache remote, InvalidationBus bus) {
        this.instance = instance;
        this.local = local;
        this.remote = remote;
        this.bus = bus;
    }

    @Override
    public String getName() {
        return local.getName();
    }

    @Override
    public Object getNativeCache() {
        return this;
    }

    @Override
    public ValueWrapper get(Object key) {
        ValueWrapper v = local.get(key);
        if (v == null) {
            v = remote.get(key);
            if (v != null) {
                local.put(key, v.get());
            }
        }
        return v;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T get(Object key, Class<T> type) {
        ValueWrapper v = get(key);
        return v == null ? null : (T) v.get();
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T get(Object key, Callable<T> valueLoader) {
        // shortcut: single-flight only within this JVM (Caffeine's get); instances can still load the same key at once. Use a Redis lock or accept it.
        return (T) local.get(key, () -> {
            ValueWrapper v = remote.get(key);
            if (v != null) {
                return v.get();
            }
            T loaded = valueLoader.call();
            remote.put(key, loaded);
            return loaded;
        });
    }

    @Override
    public void put(Object key, Object value) {
        remote.put(key, value);
        local.put(key, value);
        bus.publish(new InvalidationBus.Message(instance, getName(), key));
    }

    @Override
    public void evict(Object key) {
        remote.evict(key);
        local.evict(key);
        bus.publish(new InvalidationBus.Message(instance, getName(), key));
    }

    @Override
    public void clear() {
        remote.clear();
        local.clear();
        bus.publish(new InvalidationBus.Message(instance, getName(), null));
    }

    /** Another instance changed this key: forget our local copy (the next read goes to L2). */
    void invalidateLocal(Object key) {
        if (key == null) {
            local.clear();
        } else {
            local.evict(key);
        }
    }
}
