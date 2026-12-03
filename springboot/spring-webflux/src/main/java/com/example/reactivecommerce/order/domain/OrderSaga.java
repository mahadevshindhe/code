package com.example.reactivecommerce.order.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.example.reactivecommerce.order.domain.Order.SagaStep;
import com.example.reactivecommerce.shared.events.CommerceMessage;
import com.example.reactivecommerce.shared.events.CommerceMessage.AuthorizePayment;
import com.example.reactivecommerce.shared.events.CommerceMessage.CreateShipment;
import com.example.reactivecommerce.shared.events.CommerceMessage.InventoryRejected;
import com.example.reactivecommerce.shared.events.CommerceMessage.InventoryReserved;
import com.example.reactivecommerce.shared.events.CommerceMessage.OrderCancelled;
import com.example.reactivecommerce.shared.events.CommerceMessage.OrderConfirmed;
import com.example.reactivecommerce.shared.events.CommerceMessage.OrderLine;
import com.example.reactivecommerce.shared.events.CommerceMessage.OrderPlaced;
import com.example.reactivecommerce.shared.events.CommerceMessage.PaymentAuthorized;
import com.example.reactivecommerce.shared.events.CommerceMessage.PaymentDeclined;
import com.example.reactivecommerce.shared.events.CommerceMessage.ReleaseInventory;
import com.example.reactivecommerce.shared.events.CommerceMessage.ReserveInventory;
import com.example.reactivecommerce.shared.events.CommerceMessage.ShipmentCreated;
import com.example.reactivecommerce.shared.events.CommerceMessage.ShipmentFailed;
import com.example.reactivecommerce.shared.events.CommerceMessage.VoidPayment;

/**
 * The order-fulfilment saga as a pure function: (current order, incoming event) gives (new order,
 * messages to send). It has no I/O, so it is unit-tested exhaustively, and the infrastructure only
 * loads, saves and publishes.
 *
 * <pre>
 * STARTED --OrderPlaced--> AWAITING_INVENTORY --InventoryReserved--> AWAITING_PAYMENT --PaymentAuthorized--> AWAITING_SHIPMENT --ShipmentCreated--> COMPLETED
 *                                |                                          |                                         |
 *                         InventoryRejected                          PaymentDeclined                           ShipmentFailed
 *                                v                                          v  + ReleaseInventory                     v  + VoidPayment + ReleaseInventory
 *                              FAILED                                     FAILED                                    FAILED
 * </pre>
 * Compensations undo, in reverse order, the steps that already succeeded. An event that does
 * not fit the current step (a duplicate, a late arrival, or one of the saga's own OrderConfirmed
 * events) yields no decision. The saga is therefore safe to replay.
 */
public final class OrderSaga {

    public record Decision(Order order, List<CommerceMessage> outgoing) {
    }

    private OrderSaga() {
    }

    public static Optional<Decision> decide(Order o, CommerceMessage event, Instant now) {
        SagaStep step = o.sagaStep();
        return Optional.ofNullable(switch (event) {
            case OrderPlaced _ when step == SagaStep.STARTED -> new Decision(o.advance(SagaStep.AWAITING_INVENTORY, now),
                    List.of(new ReserveInventory(o.id(), o.lines().stream().map(l -> new OrderLine(l.productId(), l.quantity())).toList())));
            case InventoryReserved _ when step == SagaStep.AWAITING_INVENTORY -> new Decision(o.advance(SagaStep.AWAITING_PAYMENT, now),
                    List.of(new AuthorizePayment(o.id(), o.customerId(), o.total())));
            case InventoryRejected e when step == SagaStep.AWAITING_INVENTORY -> cancel(o, e.reason(), now);
            case PaymentAuthorized e when step == SagaStep.AWAITING_PAYMENT -> new Decision(o.paymentAuthorized(e.reference(), now),
                    List.of(new CreateShipment(o.id(), o.customerId(), o.carrier())));
            case PaymentDeclined e when step == SagaStep.AWAITING_PAYMENT -> cancel(o, e.reason(), now, new ReleaseInventory(o.id()));
            case ShipmentCreated e when step == SagaStep.AWAITING_SHIPMENT -> new Decision(o.confirm(e.trackingNumber(), now),
                    List.of(new OrderConfirmed(o.id(), o.customerId(), e.trackingNumber())));
            case ShipmentFailed e when step == SagaStep.AWAITING_SHIPMENT ->
                    cancel(o, e.reason(), now, new VoidPayment(o.id()), new ReleaseInventory(o.id()));
            default -> null;
        });
    }

    private static Decision cancel(Order o, String reason, Instant now, CommerceMessage... compensations) {
        List<CommerceMessage> out = new java.util.ArrayList<>(List.of(compensations));
        out.add(new OrderCancelled(o.id(), o.customerId(), reason));
        return new Decision(o.cancel(reason, now), List.copyOf(out));
    }
}
