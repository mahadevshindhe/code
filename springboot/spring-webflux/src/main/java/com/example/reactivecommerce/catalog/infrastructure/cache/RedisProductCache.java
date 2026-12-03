package com.example.reactivecommerce.catalog.infrastructure.cache;

import java.time.Duration;
import java.util.UUID;

import org.springframework.data.redis.connection.ReactiveRedisConnectionFactory;
import org.springframework.data.redis.core.ReactiveRedisTemplate;
import org.springframework.data.redis.serializer.JacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import org.springframework.data.redis.serializer.StringRedisSerializer;
import org.springframework.stereotype.Component;

import com.example.reactivecommerce.catalog.application.ProductCache;
import com.example.reactivecommerce.catalog.domain.Product;

import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/**
 * Redis adapter (Lettuce, non-blocking). Values are JSON, readable in {@code redis-cli} and
 * independent of Java serialization. Every operation has a short timeout: a hung Redis must
 * cost a request at most 200 ms, then the service falls back to Postgres.
 */
@Component
/*
 * publishOn(parallel()) after EVERY Redis call: Lettuce emits results on its I/O event loop, and the app
 * shares ONE connection, so one thread. Without the hop, everything downstream (the rest of the request,
 * down to writing the HTTP response) ran on that thread, and every other Redis reply queued behind it.
 * Found by the Stage 9 load test: one Lettuce thread at 37 s CPU, cache calls timing out at 200 ms, every
 * product read falling back to Postgres, R2DBC pool saturated (169 waiting). See the blueprint risks.
 */
class RedisProductCache implements ProductCache {

    static final String KEY_PREFIX = "catalog:product:";
    static final Duration TTL = Duration.ofMinutes(10);
    private static final Duration OPERATION_TIMEOUT = Duration.ofMillis(200);

    private final ReactiveRedisTemplate<String, Product> redis;

    RedisProductCache(ReactiveRedisConnectionFactory connections) {
        this.redis = new ReactiveRedisTemplate<>(connections, RedisSerializationContext
                .<String, Product>newSerializationContext(StringRedisSerializer.UTF_8)
                .value(new JacksonJsonRedisSerializer<>(Product.class))
                .build());
    }

    @Override
    public Mono<Product> get(UUID id) {
        return redis.opsForValue().get(KEY_PREFIX + id).timeout(OPERATION_TIMEOUT).publishOn(Schedulers.parallel());
    }

    @Override
    public Mono<Void> put(Product product) {
        // The TTL bounds staleness even if an eviction is lost
        return redis.opsForValue().set(KEY_PREFIX + product.id(), product, TTL).timeout(OPERATION_TIMEOUT)
                .publishOn(Schedulers.parallel()).then();
    }

    @Override
    public Mono<Void> evict(UUID id) {
        return redis.delete(KEY_PREFIX + id).timeout(OPERATION_TIMEOUT).publishOn(Schedulers.parallel()).then();
    }
}
