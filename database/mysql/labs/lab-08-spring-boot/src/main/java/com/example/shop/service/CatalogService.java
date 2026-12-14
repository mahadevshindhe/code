package com.example.shop.service;

import com.example.shop.domain.Product;
import com.example.shop.repo.ProductRepository;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

/** Cache-aside with Spring's cache abstraction (topic 59). Cache DTOs, never managed entities. */
@Service
public class CatalogService {
    public record ProductView(Long id, String sku, String name, BigDecimal price) {
        static ProductView of(Product p) { return new ProductView(p.getId(), p.getSku(), p.getName(), p.getPrice()); }
    }

    private final ProductRepository products;

    public CatalogService(ProductRepository products) { this.products = products; }

    @Cacheable(cacheNames = "productBySku", key = "#sku")
    @Transactional(readOnly = true)
    public ProductView findBySku(String sku) {
        return products.findBySku(sku).map(ProductView::of).orElseThrow();
    }

    // Evicts when the method returns. Strictly it should evict after commit (a concurrent reader could
    // re-cache the old value in between): use @TransactionalEventListener(phase = AFTER_COMMIT) for that.
    @CacheEvict(cacheNames = "productBySku", key = "#sku")
    @Transactional
    public void changePrice(String sku, BigDecimal price) {
        products.findBySku(sku).orElseThrow().setPrice(price);
    }
}
