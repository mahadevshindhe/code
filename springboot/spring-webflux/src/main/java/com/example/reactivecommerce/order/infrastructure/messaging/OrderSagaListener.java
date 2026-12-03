package com.example.reactivecommerce.order.infrastructure.messaging;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import com.example.reactivecommerce.order.application.OrderService;
import com.example.reactivecommerce.platform.messaging.MessageListenerSupport;
import com.example.reactivecommerce.shared.events.Topics;

import reactor.core.publisher.Mono;

/** The orchestrator listens to the events of every participant. Commands are what it sends, never what it receives. */
@Component
class OrderSagaListener {

    private final MessageListenerSupport support;
    private final OrderService orders;

    OrderSagaListener(MessageListenerSupport support, OrderService orders) {
        this.support = support;
        this.orders = orders;
    }

    @KafkaListener(id = OrderService.SAGA_CONSUMER, groupId = OrderService.SAGA_CONSUMER,
            topics = {Topics.ORDER_EVENTS, Topics.INVENTORY_EVENTS, Topics.PAYMENT_EVENTS, Topics.SHIPMENT_EVENTS})
    Mono<Void> onEvent(ConsumerRecord<String, String> record) {
        return support.handle(OrderService.SAGA_CONSUMER, record, orders::onSagaMessage);
    }
}
