package com.example.reactivecommerce.catalog.infrastructure.persistence;

import java.util.Map;
import java.util.UUID;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Repository;

import com.example.reactivecommerce.catalog.application.ProductRepository;
import com.example.reactivecommerce.catalog.domain.Product;
import com.example.reactivecommerce.platform.error.ConflictException;
import com.example.reactivecommerce.shared.Money;
import com.example.reactivecommerce.shared.paging.PageQuery;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Repository
class R2dbcProductRepository implements ProductRepository {

    /** Domain sort names -> entity property names (the API never sees column names). */
    private static final Map<String, String> SORT_PROPERTY = Map.of(
            "name", "name", "createdAt", "createdAt", "price", "priceAmount");

    private final SpringDataProductRepository repository;

    R2dbcProductRepository(SpringDataProductRepository repository) {
        this.repository = repository;
    }

    @Override
    public Mono<Product> findById(UUID id) {
        return repository.findById(id).map(R2dbcProductRepository::toDomain);
    }

    @Override
    public Mono<Product> save(Product product) {
        return repository.save(toEntity(product))
                .map(R2dbcProductRepository::toDomain)
                .onErrorMap(DuplicateKeyException.class,
                        e -> new ConflictException("A product with SKU '%s' already exists".formatted(product.sku()), e));
    }

    @Override
    public Flux<Product> findActivePage(String category, PageQuery query) {
        Sort sort = Sort.by(query.ascending() ? Sort.Direction.ASC : Sort.Direction.DESC, SORT_PROPERTY.get(query.sortField()))
                .and(Sort.by("id"));
        PageRequest page = PageRequest.of(query.page(), query.size(), sort);
        Flux<ProductEntity> rows = category == null
                ? repository.findByActiveTrue(page)
                : repository.findByCategoryAndActiveTrue(category, page);
        return rows.map(R2dbcProductRepository::toDomain);
    }

    @Override
    public Mono<Long> countActive(String category) {
        return category == null ? repository.countByActiveTrue() : repository.countByCategoryAndActiveTrue(category);
    }

    private static Product toDomain(ProductEntity e) {
        return new Product(e.id(), e.sku(), e.name(), e.description(), e.category(),
                new Money(e.priceAmount(), e.priceCurrency()), e.active(), e.version(), e.createdAt(), e.updatedAt());
    }

    private static ProductEntity toEntity(Product p) {
        return new ProductEntity(p.id(), p.sku(), p.name(), p.description(), p.category(),
                p.price().amount(), p.price().currency(), p.active(), p.version(), p.createdAt(), p.updatedAt());
    }
}
