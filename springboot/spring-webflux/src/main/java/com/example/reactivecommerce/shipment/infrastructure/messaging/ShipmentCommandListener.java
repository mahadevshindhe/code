package com.example.reactivecommerce.shipment.infrastructure.messaging;

import java.time.Clock;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Component;

import com.example.reactivecommerce.platform.messaging.IdempotentHandler;
import com.example.reactivecommerce.platform.messaging.MessageCodec;
import com.example.reactivecommerce.platform.messaging.MessageListenerSupport;
import com.example.reactivecommerce.platform.messaging.Outbox;
import com.example.reactivecommerce.shared.events.CommerceMessage.CreateShipment;
import com.example.reactivecommerce.shared.events.CommerceMessage.ShipmentCreated;
import com.example.reactivecommerce.shared.events.CommerceMessage.ShipmentFailed;
import com.example.reactivecommerce.shared.events.Topics;
import com.example.reactivecommerce.shipment.application.CarrierGateway;

import reactor.core.publisher.Mono;

/** Books the shipment with the chosen carrier: success or failure both become events, so the saga always gets an answer. */
@Component
class ShipmentCommandListener {

    static final String CONSUMER = "shipment";
    private static final Logger log = LoggerFactory.getLogger(ShipmentCommandListener.class);

    private final MessageListenerSupport support;
    private final IdempotentHandler idempotent;
    private final CarrierGateway carriers;
    private final Outbox outbox;
    private final DatabaseClient db;
    private final Clock clock;

    ShipmentCommandListener(MessageListenerSupport support, IdempotentHandler idempotent, CarrierGateway carriers,
                            Outbox outbox, DatabaseClient db, Clock clock) {
        this.support = support;
        this.idempotent = idempotent;
        this.carriers = carriers;
        this.outbox = outbox;
        this.db = db;
        this.clock = clock;
    }

    @KafkaListener(id = CONSUMER, groupId = CONSUMER, topics = Topics.SHIPMENT_COMMANDS)
    Mono<Void> onCommand(ConsumerRecord<String, String> record) {
        return support.handle(CONSUMER, record, decoded -> switch (decoded.message()) {
            case CreateShipment cmd -> create(decoded.envelope(), cmd);
            default -> Mono.error(new IllegalArgumentException("Not a shipment command: " + decoded.envelope().type()));
        });
    }

    private Mono<Void> create(MessageCodec.Envelope envelope, CreateShipment cmd) {
        return carriers.book(cmd.carrier(), cmd.orderId())
                .flatMap(tracking -> idempotent.once(CONSUMER, envelope, db.sql("""
                                INSERT INTO shipments (order_id, carrier, tracking_number, created_at)
                                VALUES (:orderId, :carrier, :tracking, :now) ON CONFLICT (order_id) DO NOTHING""")
                        .bind("orderId", cmd.orderId()).bind("carrier", cmd.carrier()).bind("tracking", tracking)
                        .bind("now", clock.instant())
                        .then()
                        .then(outbox.append(new ShipmentCreated(cmd.orderId(), tracking)))))
                .onErrorResume(e -> !(e instanceof org.springframework.dao.DataAccessException), e -> {
                    log.warn("Shipment for order {} failed: {}", cmd.orderId(), e.toString());
                    return idempotent.once(CONSUMER, envelope,
                            outbox.append(new ShipmentFailed(cmd.orderId(), "Carrier %s could not book the shipment".formatted(cmd.carrier()))));
                });
    }
}
