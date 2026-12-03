package com.example.reactivecommerce.shared.events;

import java.util.List;

import com.example.reactivecommerce.shared.events.CommerceMessage.AuthorizePayment;
import com.example.reactivecommerce.shared.events.CommerceMessage.CreateShipment;
import com.example.reactivecommerce.shared.events.CommerceMessage.InventoryRejected;
import com.example.reactivecommerce.shared.events.CommerceMessage.InventoryReserved;
import com.example.reactivecommerce.shared.events.CommerceMessage.OrderCancelled;
import com.example.reactivecommerce.shared.events.CommerceMessage.OrderConfirmed;
import com.example.reactivecommerce.shared.events.CommerceMessage.OrderPlaced;
import com.example.reactivecommerce.shared.events.CommerceMessage.PaymentAuthorized;
import com.example.reactivecommerce.shared.events.CommerceMessage.PaymentDeclined;
import com.example.reactivecommerce.shared.events.CommerceMessage.PaymentVoided;
import com.example.reactivecommerce.shared.events.CommerceMessage.ReleaseInventory;
import com.example.reactivecommerce.shared.events.CommerceMessage.ReserveInventory;
import com.example.reactivecommerce.shared.events.CommerceMessage.ShipmentCreated;
import com.example.reactivecommerce.shared.events.CommerceMessage.ShipmentFailed;
import com.example.reactivecommerce.shared.events.CommerceMessage.VoidPayment;

/** Topic per context and direction. Commands go to the context that executes them; events come from their owner. */
public final class Topics {

    public static final String ORDER_EVENTS = "orders.events";
    public static final String INVENTORY_COMMANDS = "inventory.commands";
    public static final String INVENTORY_EVENTS = "inventory.events";
    public static final String PAYMENT_COMMANDS = "payments.commands";
    public static final String PAYMENT_EVENTS = "payments.events";
    public static final String SHIPMENT_COMMANDS = "shipments.commands";
    public static final String SHIPMENT_EVENTS = "shipments.events";

    public static final List<String> ALL = List.of(ORDER_EVENTS, INVENTORY_COMMANDS, INVENTORY_EVENTS,
            PAYMENT_COMMANDS, PAYMENT_EVENTS, SHIPMENT_COMMANDS, SHIPMENT_EVENTS);

    /** Dead-letter topic: where a message goes after its retries are exhausted. */
    public static String deadLetter(String topic) {
        return topic + ".DLT";
    }

    private Topics() {
    }

    /** Exhaustive: a new message type does not compile until it has a topic. */
    public static String of(CommerceMessage message) {
        return switch (message) {
            case OrderPlaced _, OrderConfirmed _, OrderCancelled _ -> ORDER_EVENTS;
            case ReserveInventory _, ReleaseInventory _ -> INVENTORY_COMMANDS;
            case InventoryReserved _, InventoryRejected _ -> INVENTORY_EVENTS;
            case AuthorizePayment _, VoidPayment _ -> PAYMENT_COMMANDS;
            case PaymentAuthorized _, PaymentDeclined _, PaymentVoided _ -> PAYMENT_EVENTS;
            case CreateShipment _ -> SHIPMENT_COMMANDS;
            case ShipmentCreated _, ShipmentFailed _ -> SHIPMENT_EVENTS;
        };
    }
}
