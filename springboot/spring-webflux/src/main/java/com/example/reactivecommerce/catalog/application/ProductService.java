package com.example.reactivecommerce.catalog.application;

import java.time.Clock;
import java.util.Set;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.example.reactivecommerce.catalog.domain.PriceChange;
import com.example.reactivecommerce.catalog.domain.Product;
import com.example.reactivecommerce.platform.error.ConflictException;
import com.example.reactivecommerce.platform.error.ResourceNotFoundException;
import com.example.reactivecommerce.shared.Money;
import com.example.reactivecommerce.shared.paging.PageQuery;
import com.example.reactivecommerce.shared.paging.PageResponse;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
public class ProductService {

    public static final Set<String> SORTABLE = Set.of("name", "createdAt", "price");

    /** Result of a feed import: new products, and items skipped because the SKU already exists. */
    public record ImportResult(long imported, long skipped) {
    }

    private static final Logger log = LoggerFactory.getLogger(ProductService.class);
    private static final int IMPORT_CONCURRENCY = 8;

    private final ProductRepository products;
    private final PriceTicker ticker;
    private final ProductCache cache;
    private final CatalogFeedGateway feed;
    private final Clock clock;

    public ProductService(ProductRepository products, PriceTicker ticker, ProductCache cache, CatalogFeedGateway feed,
                          Clock clock) {
        this.products = products;
        this.ticker = ticker;
        this.cache = cache;
        this.feed = feed;
        this.clock = clock;
    }

    public Mono<Product> create(String sku, String name, String description, String category, Money price) {
        return Mono.defer(() -> products.save(Product.create(sku, name, description, category, price, clock.instant())));
    }

    /**
     * Cache-aside read. Redis is an optimisation, never a dependency: any cache failure counts as a
     * miss, so a Redis outage makes reads slower, not failing.
     */
    public Mono<Product> get(UUID id) {
        return cache.get(id)
                .onErrorResume(e -> cacheFailure("get", e))
                .switchIfEmpty(Mono.defer(() -> products.findById(id)
                        .flatMap(p -> cache.put(p).onErrorResume(e -> cacheFailure("put", e)).thenReturn(p))))
                .switchIfEmpty(Mono.error(() -> new ResourceNotFoundException("Product", id)));
    }

    public Mono<PageResponse<Product>> list(String category, PageQuery query) {
        return Mono.zip(products.findActivePage(category, query).collectList(), products.countActive(category))
                .map(t -> PageResponse.of(t.getT1(), query, t.getT2()));
    }

    public Mono<Product> changePrice(UUID id, long expectedVersion, Money newPrice) {
        return load(id).flatMap(current -> {
            if (current.version() != expectedVersion) {
                return Mono.error(new ConflictException("Product %s was modified: expected version %d but is %d"
                        .formatted(id, expectedVersion, current.version())));
            }
            if (current.price().equals(newPrice)) {
                return Mono.just(current); // no-op: no write, no event
            }
            return saveAndEvict(current.changePrice(newPrice, clock.instant()))
                    // side effect only after the write succeeded
                    .doOnNext(saved -> ticker.publish(
                            new PriceChange(saved.id(), saved.sku(), current.price(), saved.price(), saved.updatedAt())));
        });
    }

    public Mono<Void> deactivate(UUID id) {
        return load(id)
                .filter(Product::active)
                .flatMap(p -> saveAndEvict(p.deactivate(clock.instant())))
                .then();
    }

    /**
     * Imports a supplier feed as it streams in. flatMap with a concurrency of 8 keeps at most 8
     * inserts in flight. That bound is the backpressure: the feed is read only as fast as the
     * database absorbs it, and the R2DBC pool is never flooded. An existing SKU is a skip, not a
     * failure, so the import can safely be re-run.
     */
    public Mono<ImportResult> importFeed(int maxItems) {
        return feed.fetch(maxItems)
                .flatMap(item -> create(item.sku(), item.name(), null, item.category(), item.price())
                        .thenReturn(true)
                        .onErrorResume(ConflictException.class, _ -> Mono.just(false)), IMPORT_CONCURRENCY)
                .reduce(new ImportResult(0, 0), (r, imported) -> imported
                        ? new ImportResult(r.imported() + 1, r.skipped())
                        : new ImportResult(r.imported(), r.skipped() + 1))
                .doOnNext(r -> log.info("Feed import finished: {}", r));
    }

    public Flux<PriceChange> priceChanges() {
        return ticker.changes();
    }

    /** Uncached read for writes: a version check against a cached copy could reject a valid update. */
    private Mono<Product> load(UUID id) {
        return products.findById(id)
                .switchIfEmpty(Mono.error(() -> new ResourceNotFoundException("Product", id)));
    }

    /** Evict AFTER the database write. Evicting first lets a concurrent read re-cache the old row. */
    private Mono<Product> saveAndEvict(Product product) {
        return products.save(product)
                .flatMap(saved -> cache.evict(saved.id()).onErrorResume(e -> cacheFailure("evict", e)).thenReturn(saved));
    }

    private static <T> Mono<T> cacheFailure(String operation, Throwable e) {
        // shortcut: a failed evict leaves a stale entry until its TTL expires; publish an invalidation event if that is too long
        log.warn("Product cache {} failed, continuing without cache: {}", operation, e.toString());
        return Mono.empty();
    }
}
