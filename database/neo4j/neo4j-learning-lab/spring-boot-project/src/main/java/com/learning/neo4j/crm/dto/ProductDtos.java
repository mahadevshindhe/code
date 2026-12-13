package com.learning.neo4j.crm.dto;

import com.learning.neo4j.crm.domain.Order;
import com.learning.neo4j.crm.domain.Product;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.PositiveOrZero;

import java.time.Instant;
import java.util.List;

public final class ProductDtos {

    private ProductDtos() {
    }

    public record ProductRequest(@NotBlank String sku, @NotBlank String name,
                                 @PositiveOrZero double price, @NotBlank String category) {
    }

    public record ProductResponse(String id, String sku, String name, double price, String category) {
        public static ProductResponse from(Product p) {
            return new ProductResponse(p.getId(), p.getSku(), p.getName(), p.getPrice(),
                    p.getCategory() == null ? null : p.getCategory().getName());
        }
    }

    public record OrderItemRequest(@NotBlank String productId, @Min(1) int quantity) {
    }

    public record OrderRequest(@NotBlank String customerId, @NotEmpty List<@Valid OrderItemRequest> items) {
    }

    public record OrderLineResponse(String productId, String name, int quantity, double lineTotal) {
    }

    public record OrderResponse(String id, String customerId, Instant orderedAt,
                                List<OrderLineResponse> lines, double total) {
        public static OrderResponse from(Order o) {
            List<OrderLineResponse> lines = o.getLines().stream()
                    .map(l -> new OrderLineResponse(l.getProduct().getId(), l.getProduct().getName(),
                            l.getQuantity(), l.getQuantity() * l.getProduct().getPrice()))
                    .toList();
            double total = lines.stream().mapToDouble(OrderLineResponse::lineTotal).sum();
            return new OrderResponse(o.getId(), o.getCustomer().getId(), o.getOrderedAt(), lines, total);
        }
    }
}
