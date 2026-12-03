package com.example.reactivecommerce.platform.messaging;

import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.TopicPartition;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.ExponentialBackOff;

import com.example.reactivecommerce.shared.events.Topics;

/**
 * Topics and failure handling. Spring Boot applies the {@link DefaultErrorHandler} bean to every
 * {@code @KafkaListener} container.
 */
@Configuration(proxyBeanMethods = false)
class KafkaConfiguration {

    /** Creates every topic and its DLT at startup (idempotent). 3 partitions: up to 3 consumers per group. */
    @Bean
    KafkaAdmin.NewTopics commerceTopics(@Value("${messaging.topics.partitions:3}") int partitions,
                                        @Value("${messaging.topics.replicas:1}") short replicas) {
        return new KafkaAdmin.NewTopics(Topics.ALL.stream()
                .flatMap(t -> java.util.stream.Stream.of(t, Topics.deadLetter(t)))
                .map(t -> TopicBuilder.name(t).partitions(partitions).replicas(replicas).build())
                .toArray(NewTopic[]::new));
    }

    /**
     * Three attempts (0.5 s, then 1 s backoff), then the record goes to {@code <topic>.DLT}, where it
     * can be inspected and replayed. A poison message no longer blocks its partition. Messages that
     * can never be parsed skip the retries.
     */
    @Bean
    DefaultErrorHandler kafkaErrorHandler(KafkaTemplate<String, String> template) {
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(template,
                (record, error) -> new TopicPartition(Topics.deadLetter(record.topic()), -1)); // -1: let Kafka pick the partition
        ExponentialBackOff backOff = new ExponentialBackOff(500, 2.0);
        backOff.setMaxAttempts(2);
        DefaultErrorHandler handler = new DefaultErrorHandler(recoverer, backOff);
        handler.addNotRetryableExceptions(MessageCodec.UnreadableMessageException.class);
        return handler;
    }
}
