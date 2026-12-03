package com.example.reactivecommerce.shared.events;

import java.util.List;
import java.util.UUID;

import com.example.reactivecommerce.shared.Money;

/**
 * The published language between contexts: every command and event that crosses Kafka. It is
 * a sealed hierarchy, so a {@code switch} over messages is checked for exhaustiveness by the
 * compiler. Adding a message type without routing it breaks the build, not production.
 *
 * <p>Every message belongs to one order, and {@code orderId} is the Kafka key. All messages of an
 * order land in one partition and are consumed in order.
 */
public sealed interface CommerceMessage {

    UUID orderId();

    record OrderLine(UUID productId, int quantity) {
    }

    // order context: events
    record OrderPlaced(UUID orderId, UUID customerId, List<OrderLine> lines, Money total, String carrier) implements CommerceMessage {
    }

    record OrderConfirmed(UUID orderId, UUID customerId, String trackingNumber) implements CommerceMessage {
    }

    record OrderCancelled(UUID orderId, UUID customerId, String reason) implements CommerceMessage {
    }

    // inventory context: commands, then events
    record ReserveInventory(UUID orderId, List<OrderLine> lines) implements CommerceMessage {
    }

    record ReleaseInventory(UUID orderId) implements CommerceMessage {
    }

    record InventoryReserved(UUID orderId) implements CommerceMessage {
    }

    record InventoryRejected(UUID orderId, String reason) implements CommerceMessage {
    }

    // payment context
    record AuthorizePayment(UUID orderId, UUID customerId, Money amount) implements CommerceMessage {
    }

    record VoidPayment(UUID orderId) implements CommerceMessage {
    }

    record PaymentAuthorized(UUID orderId, String reference) implements CommerceMessage {
    }

    record PaymentDeclined(UUID orderId, String reason) implements CommerceMessage {
    }

    record PaymentVoided(UUID orderId) implements CommerceMessage {
    }

    // shipment context
    record CreateShipment(UUID orderId, UUID customerId, String carrier) implements CommerceMessage {
    }

    record ShipmentCreated(UUID orderId, String trackingNumber) implements CommerceMessage {
    }

    record ShipmentFailed(UUID orderId, String reason) implements CommerceMessage {
    }
}
