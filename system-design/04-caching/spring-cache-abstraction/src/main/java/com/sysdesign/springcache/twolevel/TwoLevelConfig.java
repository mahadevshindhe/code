package com.sysdesign.springcache.twolevel;

import com.sysdesign.springcache.FakeTicker;
import com.sysdesign.springcache.ProductRepository;
import com.sysdesign.springcache.ProductService;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

/**
 * One application instance. The shared pieces (database, remote cache, bus, clock) are registered
 * from outside, so two contexts behave like two pods behind a load balancer.
 */
@Configuration
@EnableCaching
public class TwoLevelConfig {

    public static final Duration LOCAL_TTL = Duration.ofSeconds(30);

    @Bean
    ProductService productService(ProductRepository repository) {
        return new ProductService(repository);
    }

    @Bean
    CacheManager cacheManager(SharedInfrastructure shared, InstanceName name) {
        return new TwoLevelCacheManager(name.value(), shared.remote(), shared.bus(), LOCAL_TTL, shared.ticker());
    }

    /** What every instance shares: the database, Redis (here a ConcurrentMapCacheManager), the pub/sub bus and the clock. */
    public record SharedInfrastructure(ProductRepository db, CacheManager remote, InvalidationBus bus, FakeTicker ticker) {
    }

    public record InstanceName(String value) {
    }
}
