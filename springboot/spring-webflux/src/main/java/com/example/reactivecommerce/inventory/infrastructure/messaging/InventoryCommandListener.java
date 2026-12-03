package com.example.reactivecommerce.inventory.infrastructure.messaging;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import com.example.reactivecommerce.inventory.application.InventoryService;
import com.example.reactivecommerce.inventory.domain.Reservation;
import com.example.reactivecommerce.platform.error.BusinessRuleException;
import com.example.reactivecommerce.platform.error.ResourceNotFoundException;
import com.example.reactivecommerce.platform.messaging.IdempotentHandler;
import com.example.reactivecommerce.platform.messaging.MessageCodec;
import com.example.reactivecommerce.platform.messaging.MessageListenerSupport;
import com.example.reactivecommerce.platform.messaging.Outbox;
import com.example.reactivecommerce.shared.events.CommerceMessage.InventoryRejected;
import com.example.reactivecommerce.shared.events.CommerceMessage.InventoryReserved;
import com.example.reactivecommerce.shared.events.CommerceMessage.ReleaseInventory;
import com.example.reactivecommerce.shared.events.CommerceMessage.ReserveInventory;
import com.example.reactivecommerce.shared.events.Topics;

import reactor.core.publisher.Mono;

/**
 * Executes the saga's inventory commands with the Stage 4 use cases.
 *
 * <p>Transaction subtlety: {@code InventoryService.reserve} uses its own
 * {@code TransactionalOperator}, and here it JOINS the handler's transaction (propagation
 * REQUIRED). When the reservation fails, the participant marks the shared transaction
 * rollback-only, so the rejection cannot be written in that same transaction. The failed attempt
 * therefore rolls back completely (stock, processed marker, everything), and the rejection is
 * recorded in a fresh transaction.
 */
@Component
class InventoryCommandListener {

    static final String CONSUMER = "inventory";

    private final MessageListenerSupport support;
    private final IdempotentHandler idempotent;
    private final InventoryService inventory;
    private final Outbox outbox;

    InventoryCommandListener(MessageListenerSupport support, IdempotentHandler idempotent, InventoryService inventory, Outbox outbox) {
        this.support = support;
        this.idempotent = idempotent;
        this.inventory = inventory;
        this.outbox = outbox;
    }

    @KafkaListener(id = CONSUMER, groupId = CONSUMER, topics = Topics.INVENTORY_COMMANDS)
    Mono<Void> onCommand(ConsumerRecord<String, String> record) {
        return support.handle(CONSUMER, record, this::dispatch);
    }

    private Mono<Void> dispatch(MessageCodec.Decoded decoded) {
        var envelope = decoded.envelope();
        return switch (decoded.message()) {
            case ReserveInventory cmd -> idempotent.once(CONSUMER, envelope,
                            inventory.reserve(cmd.orderId(), cmd.lines().stream()
                                            .map(l -> new Reservation.Line(l.productId(), l.quantity())).toList())
                                    .then(outbox.append(new InventoryReserved(cmd.orderId()))))
                    .onErrorResume(BusinessRuleException.class, e -> idempotent.once(CONSUMER, envelope,
                            outbox.append(new InventoryRejected(cmd.orderId(), e.getMessage()))));
            case ReleaseInventory cmd -> idempotent.once(CONSUMER, envelope, inventory.release(cmd.orderId())
                    // Nothing was reserved (e.g. the reservation itself was rejected): nothing to undo
                    .onErrorResume(ResourceNotFoundException.class, _ -> Mono.empty()));
            default -> Mono.error(new IllegalArgumentException("Not an inventory command: " + envelope.type()));
        };
    }
}
