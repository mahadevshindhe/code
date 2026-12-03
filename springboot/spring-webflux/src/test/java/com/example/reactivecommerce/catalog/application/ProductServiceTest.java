package com.example.reactivecommerce.catalog.application;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import com.example.reactivecommerce.catalog.application.CatalogFeedGateway.FeedItem;
import com.example.reactivecommerce.catalog.application.ProductService.ImportResult;
import com.example.reactivecommerce.catalog.domain.Product;
import com.example.reactivecommerce.platform.error.ConflictException;
import com.example.reactivecommerce.shared.Money;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

/** Cache-aside rules and feed-import accounting, without infrastructure. */
class ProductServiceTest {

    private final ProductRepository repository = mock(ProductRepository.class);
    private final ProductCache cache = mock(ProductCache.class);
    private final CatalogFeedGateway feed = mock(CatalogFeedGateway.class);
    private final ProductService service = new ProductService(repository, new PriceTicker(), cache, feed,
            Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC));

    private final Product product = new Product(UUID.randomUUID(), "SKU-1", "Lamp", null, "home", Money.of("10.00", "EUR"),
            true, 0L, Instant.EPOCH, Instant.EPOCH);

    @Test
    void cacheHitDoesNotTouchTheDatabase() {
        when(cache.get(product.id())).thenReturn(Mono.just(product));
        when(repository.findById(product.id())).thenReturn(Mono.just(product)); // assembled lazily, never subscribed

        StepVerifier.create(service.get(product.id())).expectNext(product).verifyComplete();
        verify(cache, never()).put(any());
    }

    @Test
    void cacheMissLoadsFromTheDatabaseAndPopulatesTheCache() {
        when(cache.get(product.id())).thenReturn(Mono.empty());
        when(repository.findById(product.id())).thenReturn(Mono.just(product));
        when(cache.put(product)).thenReturn(Mono.empty());

        StepVerifier.create(service.get(product.id())).expectNext(product).verifyComplete();
        verify(cache).put(product);
    }

    @Test
    void redisOutageDegradesToTheDatabase() {
        when(cache.get(product.id())).thenReturn(Mono.error(new IllegalStateException("Redis down")));
        when(repository.findById(product.id())).thenReturn(Mono.just(product));
        when(cache.put(product)).thenReturn(Mono.error(new IllegalStateException("Redis down")));

        StepVerifier.create(service.get(product.id())).expectNext(product).verifyComplete();
    }

    @Test
    void priceChangeReadsTheDatabaseAndEvictsAfterTheWrite() {
        when(repository.findById(product.id())).thenReturn(Mono.just(product));
        when(repository.save(any())).thenAnswer(i -> Mono.just(i.getArgument(0)));
        when(cache.evict(product.id())).thenReturn(Mono.empty());

        StepVerifier.create(service.changePrice(product.id(), 0, Money.of("12.00", "EUR")))
                .expectNextMatches(p -> p.price().equals(Money.of("12.00", "EUR")))
                .verifyComplete();

        verify(cache, never()).get(any()); // writes never trust the cache for the version check
        InOrder order = inOrder(repository, cache);
        order.verify(repository).save(any());
        order.verify(cache).evict(product.id());
    }

    @Test
    void feedImportCountsExistingSkusAsSkipped() {
        when(feed.fetch(3)).thenReturn(Flux.just(item("A"), item("B"), item("C")));
        when(repository.save(any())).thenAnswer(i -> ((Product) i.getArgument(0)).sku().equals("B")
                ? Mono.error(new ConflictException("exists"))
                : Mono.just(i.getArgument(0)));

        StepVerifier.create(service.importFeed(3)).expectNext(new ImportResult(2, 1)).verifyComplete();
    }

    private static FeedItem item(String sku) {
        return new FeedItem(sku, "Item " + sku, "books", Money.of("5.00", "EUR"));
    }
}
