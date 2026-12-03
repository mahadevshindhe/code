package com.example.reactivecommerce.payment.infrastructure;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import com.example.reactivecommerce.payment.application.PaymentService;
import com.example.reactivecommerce.platform.messaging.MessageListenerSupport;
import com.example.reactivecommerce.shared.events.CommerceMessage.AuthorizePayment;
import com.example.reactivecommerce.shared.events.CommerceMessage.VoidPayment;
import com.example.reactivecommerce.shared.events.Topics;

import reactor.core.publisher.Mono;

@Component
class PaymentCommandListener {

    private final MessageListenerSupport support;
    private final PaymentService payments;

    PaymentCommandListener(MessageListenerSupport support, PaymentService payments) {
        this.support = support;
        this.payments = payments;
    }

    @KafkaListener(id = PaymentService.CONSUMER, groupId = PaymentService.CONSUMER, topics = Topics.PAYMENT_COMMANDS)
    Mono<Void> onCommand(ConsumerRecord<String, String> record) {
        return support.handle(PaymentService.CONSUMER, record, decoded -> switch (decoded.message()) {
            case AuthorizePayment cmd -> payments.authorize(decoded.envelope(), cmd);
            case VoidPayment cmd -> payments.voidPayment(decoded.envelope(), cmd);
            default -> Mono.error(new IllegalArgumentException("Not a payment command: " + decoded.envelope().type()));
        });
    }
}
