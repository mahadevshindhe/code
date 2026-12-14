package com.example.shop;

import com.example.shop.service.CatalogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.CacheManager;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

/** Topic 59: cache-aside; hits skip the database, writes evict. */
class CachingTest extends AbstractMySqlIT {

    @Autowired CatalogService catalog;
    @Autowired CacheManager cacheManager;

    @BeforeEach
    void clearCaches() {
        cacheManager.getCacheNames().forEach(name -> cacheManager.getCache(name).clear());
        newProduct("CACHED", "10.00", 1);
    }

    @Test
    void secondReadIsServedFromCacheAndAnUpdateEvicts() {
        assertThat(countStatements(() -> catalog.findBySku("CACHED"))).isEqualTo(1);   // miss -> SELECT
        assertThat(countStatements(() -> catalog.findBySku("CACHED"))).isZero();       // hit -> no SQL

        catalog.changePrice("CACHED", new BigDecimal("12.00"));                         // @CacheEvict

        assertThat(countStatements(() -> catalog.findBySku("CACHED"))).isEqualTo(1);   // reloaded
        assertThat(catalog.findBySku("CACHED").price()).isEqualByComparingTo("12.00");
    }
}
