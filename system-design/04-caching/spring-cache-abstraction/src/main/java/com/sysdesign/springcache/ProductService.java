package com.sysdesign.springcache;

import org.springframework.cache.annotation.CacheConfig;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.CachePut;
import org.springframework.cache.annotation.Cacheable;

import java.util.List;

/**
 * The caching annotations in one place. Spring wraps this bean in a proxy; the annotations only work
 * when a call comes in through that proxy (see findViaSelfCall).
 */
@CacheConfig(cacheNames = "products")
public class ProductService {

    private final ProductRepository repository;

    public ProductService(ProductRepository repository) {
        this.repository = repository;
    }

    /** Cache-aside in one annotation. Misses (null) are not cached, so unknown ids hit the database every time. */
    @Cacheable(key = "#id", unless = "#result == null")
    public Product find(long id) {
        return repository.findById(id);
    }

    /** Same lookup, but null results are cached too (protects the database from repeated lookups of ids that don't exist). */
    @Cacheable(cacheNames = "productsOrNull", key = "#id")
    public Product findCachingMisses(long id) {
        return repository.findById(id);
    }

    /** No key attribute: Spring's SimpleKeyGenerator builds SimpleKey[query, page] from all arguments. */
    @Cacheable(cacheNames = "search")
    public List<Product> search(String query, int page) {
        return repository.search(query, page);
    }

    /** Always runs, then stores the result: the cache is updated, not just invalidated. */
    @CachePut(key = "#result.id()")
    public Product update(Product product) {
        return repository.save(product);
    }

    @CacheEvict(key = "#id")
    public void delete(long id) {
        repository.delete(id);
    }

    /** search results can contain any product, so a write throws them all away. */
    @CacheEvict(cacheNames = "search", allEntries = true)
    public void productsChanged() {
    }

    /** Self-invocation: this.find() bypasses the proxy, so nothing is cached. */
    public Product findViaSelfCall(long id) {
        return find(id);
    }

    /** sync = true: concurrent misses on one key wait for a single load (Caffeine's get(key, loader)). */
    @Cacheable(cacheNames = "prices", key = "#id", sync = true)
    public Product priceSync(long id) {
        return repository.findById(id);
    }

    /** Without sync every concurrent miss loads: a cache stampede. */
    @Cacheable(cacheNames = "pricesNoSync", key = "#id")
    public Product priceNoSync(long id) {
        return repository.findById(id);
    }
}
