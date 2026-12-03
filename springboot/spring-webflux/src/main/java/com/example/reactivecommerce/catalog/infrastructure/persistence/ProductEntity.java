package com.example.reactivecommerce.catalog.infrastructure.persistence;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.relational.core.mapping.Table;

/** Money is flattened into two columns: R2DBC has no embedded-value support as rich as JPA's. */
@Table("products")
record ProductEntity(@Id UUID id, String sku, String name, String description, String category,
                     BigDecimal priceAmount, String priceCurrency, boolean active, @Version Long version,
                     Instant createdAt, Instant updatedAt) {

    ProductEntity withId(UUID newId) {
        return new ProductEntity(newId, sku, name, description, category, priceAmount, priceCurrency, active,
                version, createdAt, updatedAt);
    }

    ProductEntity withVersion(Long newVersion) {
        return new ProductEntity(id, sku, name, description, category, priceAmount, priceCurrency, active,
                newVersion, createdAt, updatedAt);
    }
}
