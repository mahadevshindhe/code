package com.sysdesign.springcache;

import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

/**
 * Local caching with Caffeine. In Spring Boot the same thing is spring.cache.type=caffeine and
 * spring.cache.caffeine.spec=maximumSize=10000,expireAfterWrite=10m, plus a customizer for per-cache settings.
 */
@Configuration
@EnableCaching
public class CaffeineConfig {

    @Bean
    FakeTicker ticker() {
        return new FakeTicker();
    }

    @Bean
    ProductRepository productRepository() {
        return new ProductRepository();
    }

    @Bean
    ProductService productService(ProductRepository repository) {
        return new ProductService(repository);
    }

    @Bean
    CacheManager cacheManager(FakeTicker ticker) {
        CaffeineCacheManager manager = new CaffeineCacheManager();
        // default for every cache: bounded, with a TTL, with stats
        manager.setCaffeine(Caffeine.newBuilder().maximumSize(10_000).expireAfterWrite(Duration.ofMinutes(10)).ticker(ticker).recordStats());
        // per-cache override: prices change often
        manager.registerCustomCache("prices",
                Caffeine.newBuilder().maximumSize(1_000).expireAfterWrite(Duration.ofSeconds(30)).ticker(ticker).recordStats().build());
        return manager;
    }
}
