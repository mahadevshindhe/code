package com.sysdesign.springcache;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.aop.support.AopUtils;
import org.springframework.cache.CacheManager;
import org.springframework.cache.interceptor.SimpleKey;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SpringCacheTest {

    private AnnotationConfigApplicationContext ctx;
    private ProductService service;
    private ProductRepository db;
    private CacheManager caches;

    @BeforeEach
    void start() {
        ctx = new AnnotationConfigApplicationContext(CaffeineConfig.class);
        service = ctx.getBean(ProductService.class);
        db = ctx.getBean(ProductRepository.class);
        caches = ctx.getBean(CacheManager.class);
    }

    @AfterEach
    void stop() {
        ctx.close();
    }

    @Test
    void serviceIsProxied() {
        assertTrue(AopUtils.isAopProxy(service));
    }

    @Test
    void cacheablePutAndEvict() {
        service.find(1);
        service.find(1);
        assertEquals(1, db.calls());
        service.update(new Product(1, "p", BigDecimal.ONE));
        assertEquals(BigDecimal.ONE, service.find(1).price());
        assertEquals(2, db.calls(), "@CachePut refreshed the entry");
        service.delete(1);
        assertNull(caches.getCache("products").get(1L));
    }

    @Test
    void keysNullsAndAllEntries() {
        service.search("product", 0);
        assertNotNull(caches.getCache("search").get(new SimpleKey("product", 0)));
        service.productsChanged();
        assertNull(caches.getCache("search").get(new SimpleKey("product", 0)));

        service.find(999);
        service.find(999);
        assertEquals(3, db.calls(), "unless = null: misses are not cached");
        service.findCachingMisses(999);
        service.findCachingMisses(999);
        assertEquals(4, db.calls(), "null cached once");
    }

    @Test
    void selfInvocationBypassesTheCache() {
        service.findViaSelfCall(42);
        service.findViaSelfCall(42);
        assertEquals(2, db.calls());
        assertNull(caches.getCache("products").get(42L));
    }

    @Test
    void perCacheTtl() {
        FakeTicker ticker = ctx.getBean(FakeTicker.class);
        service.priceSync(5);
        service.find(5);
        ticker.advance(Duration.ofSeconds(31));
        service.priceSync(5);
        service.find(5);
        assertEquals(3, db.calls(), "prices expired after 30 s; products (10 min) did not");
    }

    @Test
    void syncCollapsesConcurrentMisses() throws Exception {
        assertEquals(1, SpringCacheDemo.concurrentMisses(service, db, true, 60));
        assertTrue(SpringCacheDemo.concurrentMisses(service, db, false, 61) > 1);
    }

    @Test
    void twoLevelCacheNeedsInvalidationMessages() {
        assertEquals(List.of("17", "12.50"), SpringCacheDemo.twoInstances(false, false));
        assertEquals(List.of("12.50", "12.50"), SpringCacheDemo.twoInstances(true, false));
    }
}
