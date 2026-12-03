package com.example.reactivecommerce.catalog.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.example.reactivecommerce.catalog.domain.PriceChange;
import com.example.reactivecommerce.catalog.domain.Product;
import com.example.reactivecommerce.platform.web.RequestParams;
import com.example.reactivecommerce.shared.Money;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class ProductDtos {

    private ProductDtos() {
    }

    public record PriceDto(
            @NotNull @DecimalMin("0.00") @Digits(integer = 17, fraction = 2) BigDecimal amount,
            @NotBlank @Pattern(regexp = "[A-Z]{3}", message = "must be an ISO-4217 code") String currency) {

        /** Bean Validation checks the shape; Money checks that the code really is ISO-4217. */
        Money toMoney() {
            try {
                return new Money(amount, currency);
            } catch (IllegalArgumentException e) {
                throw RequestParams.invalid("price.currency", "unknown currency " + currency);
            }
        }

        static PriceDto from(Money money) {
            return new PriceDto(money.amount(), money.currency());
        }
    }

    public record CreateProductRequest(
            @NotBlank @Size(max = 64) @Pattern(regexp = "[A-Z0-9-]+", message = "must be upper-case letters, digits or '-'") String sku,
            @NotBlank @Size(max = 200) String name,
            @Size(max = 2000) String description,
            @NotBlank @Size(max = 64) String category,
            @NotNull @Valid PriceDto price) {
    }

    public record ChangePriceRequest(@NotNull Long version, @NotNull @Valid PriceDto price) {
    }

    public record ProductResponse(UUID id, String sku, String name, String description, String category,
                                  PriceDto price, boolean active, long version, Instant createdAt, Instant updatedAt) {

        static ProductResponse from(Product p) {
            return new ProductResponse(p.id(), p.sku(), p.name(), p.description(), p.category(),
                    PriceDto.from(p.price()), p.active(), p.version(), p.createdAt(), p.updatedAt());
        }
    }

    public record PriceChangeResponse(UUID productId, String sku, PriceDto oldPrice, PriceDto newPrice, Instant changedAt) {

        static PriceChangeResponse from(PriceChange c) {
            return new PriceChangeResponse(c.productId(), c.sku(), PriceDto.from(c.oldPrice()), PriceDto.from(c.newPrice()), c.changedAt());
        }
    }
}
