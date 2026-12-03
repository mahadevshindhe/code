package com.example.reactivecommerce.notification;

import static org.springframework.data.mongodb.core.query.Criteria.where;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.annotation.Id;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.ReactiveMongoTemplate;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;

import com.example.reactivecommerce.platform.messaging.MessageCodec;
import com.example.reactivecommerce.platform.messaging.MessageListenerSupport;
import com.example.reactivecommerce.shared.events.CommerceMessage.OrderCancelled;
import com.example.reactivecommerce.shared.events.CommerceMessage.OrderConfirmed;
import com.example.reactivecommerce.shared.events.CommerceMessage.OrderPlaced;
import com.example.reactivecommerce.shared.events.Topics;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Choreography: nobody tells this context what to do. It reacts to order events on its own
 * consumer group, and the saga does not know it exists. A failure here (Mongo down) delays
 * notifications but can never block or cancel an order.
 *
 * <p>Idempotency without a transaction: Mongo is not part of the Postgres transaction, so
 * duplicates are rejected by a unique index on {@code eventId}. The insert is the deduplication.
 *
 * <p>A small, read-focused context: one class instead of layers is a deliberate choice here.
 */
@Service
public class NotificationService {

    static final String CONSUMER = "notification";
    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    @Document("notifications")
    public record Notification(@Id String id, @Indexed(unique = true) UUID eventId, @Indexed UUID customerId, UUID orderId,
                               String type, String message, Instant createdAt) {
    }

    private final MessageListenerSupport support;
    private final ReactiveMongoTemplate mongo;

    NotificationService(MessageListenerSupport support, ReactiveMongoTemplate mongo) {
        this.support = support;
        this.mongo = mongo;
    }

    @KafkaListener(id = CONSUMER, groupId = CONSUMER, topics = Topics.ORDER_EVENTS)
    Mono<Void> onOrderEvent(ConsumerRecord<String, String> record) {
        return support.handle(CONSUMER, record, this::notifyCustomer);
    }

    private Mono<Void> notifyCustomer(MessageCodec.Decoded decoded) {
        var e = decoded.envelope();
        Notification n = switch (decoded.message()) {
            case OrderPlaced m -> notification(e, m.customerId(), "We received your order (total %s %s)."
                    .formatted(m.total().amount(), m.total().currency()));
            case OrderConfirmed m -> notification(e, m.customerId(), "Your order is confirmed. Tracking number: " + m.trackingNumber());
            case OrderCancelled m -> notification(e, m.customerId(), "Your order was cancelled: " + m.reason());
            default -> null; // other order-topic messages are not customer-facing
        };
        if (n == null) {
            return Mono.empty();
        }
        return mongo.insert(n)
                .doOnNext(saved -> log.debug("Notified customer {} about {}", saved.customerId(), saved.type()))
                .onErrorResume(DuplicateKeyException.class, _ -> Mono.empty()) // redelivery: already notified
                .then();
    }

    private static Notification notification(MessageCodec.Envelope e, UUID customerId, String message) {
        return new Notification(null, e.eventId(), customerId, e.orderId(), e.type(), message,
                Instant.now().truncatedTo(ChronoUnit.MILLIS)); // BSON dates hold milliseconds
    }

    public Flux<Notification> latest(UUID customerId, int limit) {
        return mongo.find(Query.query(where("customerId").is(customerId))
                .with(Sort.by(Sort.Direction.DESC, "createdAt")).limit(limit), Notification.class);
    }

    /** New notifications for one customer, from any instance (change stream filtered on the server side). */
    public Flux<Notification> live(UUID customerId) {
        return mongo.changeStream(Notification.class)
                .watchCollection("notifications")
                .filter(where("operationType").is("insert").and("fullDocument.customerId").is(customerId))
                .listen()
                .mapNotNull(event -> event.getBody());
    }
}
