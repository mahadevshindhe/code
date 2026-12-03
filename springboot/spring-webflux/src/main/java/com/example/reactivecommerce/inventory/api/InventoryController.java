package com.example.reactivecommerce.inventory.api;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.example.reactivecommerce.inventory.application.InventoryService;
import com.example.reactivecommerce.inventory.domain.Reservation;
import com.example.reactivecommerce.inventory.domain.StockItem;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@RestController
@RequestMapping("/api/v1/inventory")
class InventoryController {

    record StockResponse(UUID productId, int onHand, int reserved, int available, long version, Instant updatedAt) {
        static StockResponse from(StockItem s) {
            return new StockResponse(s.productId(), s.onHand(), s.reserved(), s.available(), s.version(), s.updatedAt());
        }
    }

    record RestockRequest(@NotNull @Positive @Max(1_000_000) Integer quantity) {
    }

    record LineDto(@NotNull UUID productId, @NotNull @Positive @Max(10_000) Integer quantity) {
    }

    record ReserveRequest(@NotNull UUID orderId, @NotEmpty @Size(max = 100) List<@Valid @NotNull LineDto> lines) {
    }

    record ReservationResponse(UUID id, UUID orderId, String status, List<LineDto> lines, Instant createdAt) {
        static ReservationResponse from(Reservation r) {
            return new ReservationResponse(r.id(), r.orderId(), r.status().name(),
                    r.lines().stream().map(l -> new LineDto(l.productId(), l.quantity())).toList(), r.createdAt());
        }
    }

    private final InventoryService inventory;

    InventoryController(InventoryService inventory) {
        this.inventory = inventory;
    }

    @GetMapping("/{productId}")
    Mono<StockResponse> stock(@PathVariable UUID productId) {
        return inventory.stock(productId).map(StockResponse::from);
    }

    @PostMapping("/{productId}/restock")
    Mono<StockResponse> restock(@PathVariable UUID productId, @Valid @RequestBody Mono<RestockRequest> body) {
        return body.flatMap(r -> inventory.restock(productId, r.quantity())).map(StockResponse::from);
    }

    /** Pulls the on-hand count from the external warehouse system. */
    @PutMapping("/{productId}/sync")
    Mono<StockResponse> sync(@PathVariable UUID productId) {
        return inventory.syncWithWarehouse(productId).map(StockResponse::from);
    }

    @GetMapping("/low-stock")
    Flux<StockResponse> lowStock(@RequestParam(defaultValue = "5") @Min(0) int threshold,
                                 @RequestParam(defaultValue = "50") @Min(1) @Max(500) int limit) {
        return inventory.lowStock(threshold, limit).map(StockResponse::from);
    }

    /** Idempotent per orderId: a replay returns the existing reservation (still 201, same body). */
    @PostMapping("/reservations")
    @ResponseStatus(HttpStatus.CREATED)
    Mono<ReservationResponse> reserve(@Valid @RequestBody Mono<ReserveRequest> body) {
        return body.flatMap(r -> inventory.reserve(r.orderId(),
                        r.lines().stream().map(l -> new Reservation.Line(l.productId(), l.quantity())).toList()))
                .map(ReservationResponse::from);
    }

    @GetMapping("/reservations/{orderId}")
    Mono<ReservationResponse> reservation(@PathVariable UUID orderId) {
        return inventory.reservation(orderId).map(ReservationResponse::from);
    }

    @DeleteMapping("/reservations/{orderId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    Mono<Void> release(@PathVariable UUID orderId) {
        return inventory.release(orderId);
    }
}
