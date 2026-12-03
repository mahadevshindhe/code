package com.example.reactivecommerce.platform.messaging;

import java.util.function.Function;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.example.reactivecommerce.platform.web.CorrelationId;
import com.example.reactivecommerce.shared.events.CommerceMessage;

import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;
import io.micrometer.observation.contextpropagation.ObservationThreadLocalAccessor;
import reactor.core.publisher.Mono;

/**
 * Shared plumbing for {@code @KafkaListener} methods that return {@code Mono<Void>}.
 * spring-kafka subscribes to the Mono and commits the offset when it completes. An error goes
 * to the container's error handler (retries, then DLT). The listener thread is free in the
 * meantime: a pipeline doing I/O does not hold the consumer thread.
 */
@Component
public class MessageListenerSupport {

    private static final Logger log = LoggerFactory.getLogger(MessageListenerSupport.class);

    private final MessageCodec codec;
    private final ObservationRegistry observations;

    public MessageListenerSupport(MessageCodec codec, ObservationRegistry observations) {
        this.codec = codec;
        this.observations = observations;
    }

    public Mono<Void> handle(String consumer, ConsumerRecord<String, String> record,
                             Function<MessageCodec.Decoded, Mono<Void>> handler) {
        // Called on the listener thread, where Spring Kafka's "process" observation is current. Captured now
        // and written into the Reactor Context, because the handler continues on other threads, and the
        // outbox rows it writes must carry this span as their parent (see Outbox#currentTraceparent).
        Observation listenerObservation = observations.getCurrentObservation();
        return Mono.fromCallable(() -> codec.read(record.value()))
                .flatMap(decoded -> {
                    CommerceMessage m = decoded.message();
                    log.debug("{} <- {} for order {}", consumer, decoded.envelope().type(), m.orderId());
                    return handler.apply(decoded)
                            // The originating request's correlation id: logs (MDC) and further outbox rows carry it on
                            .contextWrite(ctx -> ctx.put(CorrelationId.CONTEXT_KEY, decoded.envelope().correlationId()));
                })
                .contextWrite(ctx -> listenerObservation == null ? ctx : ctx.put(ObservationThreadLocalAccessor.KEY, listenerObservation))
                .doOnError(e -> log.warn("{} failed on {}-{}@{}: {}", consumer, record.topic(), record.partition(),
                        record.offset(), e.toString()));
    }
}
