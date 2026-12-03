package com.example.reactivecommerce.order.api;

import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.example.reactivecommerce.order.application.OrderService;
import com.example.reactivecommerce.order.application.OrderService.LineRequest;
import com.example.reactivecommerce.order.domain.Order;
import com.example.reactivecommerce.platform.security.CurrentUser;
import com.example.reactivecommerce.shared.Money;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import reactor.core.publisher.Mono;

@RestController
@RequestMapping("/api/v1/orders")
class OrderController {

    record LineDto(@NotNull UUID productId, @NotNull @Positive @Max(100) Integer quantity) {
    }

    record PlaceOrderRequest(@NotEmpty @Size(max = 50) List<@Valid @NotNull LineDto> lines,
                             @Pattern(regexp = "[a-z]{2,32}", message = "must be a carrier code") String carrier) {
    }

    record LineResponse(UUID productId, int quantity, Money unitPrice) {
    }

    record OrderResponse(UUID id, String status, String sagaStep, List<LineResponse> lines, Money total, String carrier,
                         String trackingNumber, String failureReason, Instant createdAt, Instant updatedAt) {
        static OrderResponse from(Order o) {
            return new OrderResponse(o.id(), o.status().name(), o.sagaStep().name(),
                    o.lines().stream().map(l -> new LineResponse(l.productId(), l.quantity(), l.unitPrice())).toList(),
                    o.total(), o.carrier(), o.trackingNumber(), o.failureReason(), o.createdAt(), o.updatedAt());
        }
    }

    record OrderPage(List<OrderResponse> items, String nextCursor) {
    }

    private final OrderService orders;

    OrderController(OrderService orders) {
        this.orders = orders;
    }

    /**
     * 202 Accepted: the order is stored, and fulfilment continues asynchronously. Poll the Location
     * URL, or watch /api/v1/notifications/live. The Idempotency-Key header is required, so a
     * client can retry after a timeout without placing a second order.
     */
    @PostMapping
    Mono<ResponseEntity<OrderResponse>> place(
            @RequestHeader("Idempotency-Key") @Pattern(regexp = "[A-Za-z0-9_-]{8,64}") String idempotencyKey,
            @Valid @RequestBody Mono<PlaceOrderRequest> body, @AuthenticationPrincipal Jwt jwt) {
        UUID customerId = CurrentUser.customerId(jwt);
        return body.flatMap(r -> orders.place(customerId, idempotencyKey,
                        r.lines().stream().map(l -> new LineRequest(l.productId(), l.quantity())).toList(),
                        r.carrier() == null ? "fastship" : r.carrier()))
                .map(o -> ResponseEntity.accepted().location(URI.create("/api/v1/orders/" + o.id())).body(OrderResponse.from(o)));
    }

    @GetMapping("/{id}")
    Mono<OrderResponse> get(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        return orders.get(id, CurrentUser.customerIdOrNull(jwt), CurrentUser.isAdmin(jwt)).map(OrderResponse::from);
    }

    /** My orders, newest first, with cursor pagination: pass {@code nextCursor} back as {@code cursor}. */
    @GetMapping
    Mono<OrderPage> mine(@RequestParam(required = false) @Size(max = 200) String cursor,
                         @RequestParam(defaultValue = "20") @Min(1) @Max(100) int limit,
                         @AuthenticationPrincipal Jwt jwt) {
        return orders.listForCustomer(CurrentUser.customerId(jwt), cursor, limit)
                .map(page -> new OrderPage(page.items().stream().map(OrderResponse::from).toList(), page.nextCursor()));
    }
}
