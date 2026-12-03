package com.example.reactivecommerce.payment.application;

import java.time.Clock;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Service;

import com.example.reactivecommerce.platform.messaging.IdempotentHandler;
import com.example.reactivecommerce.platform.messaging.MessageCodec;
import com.example.reactivecommerce.platform.messaging.Outbox;
import com.example.reactivecommerce.shared.events.CommerceMessage.AuthorizePayment;
import com.example.reactivecommerce.shared.events.CommerceMessage.PaymentAuthorized;
import com.example.reactivecommerce.shared.events.CommerceMessage.PaymentDeclined;
import com.example.reactivecommerce.shared.events.CommerceMessage.PaymentVoided;
import com.example.reactivecommerce.shared.events.CommerceMessage.VoidPayment;

import reactor.core.publisher.Mono;

/**
 * Payment participant. The external call happens BEFORE the local transaction, so no database
 * connection is held while waiting on the network. A redelivered command calls the gateway again,
 * which is safe because the gateway deduplicates on the Idempotency-Key (the order id). The
 * processed marker then makes the second local write a no-op.
 */
@Service
public class PaymentService {

    public static final String CONSUMER = "payment";
    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private static final String INSERT = """
            INSERT INTO payments (order_id, amount, currency, status, gateway_reference, failure_reason, created_at, updated_at)
            VALUES (:orderId, :amount, :currency, :status, :reference, :reason, :now, :now)
            ON CONFLICT (order_id) DO NOTHING""";

    private final PaymentGateway gateway;
    private final IdempotentHandler idempotent;
    private final Outbox outbox;
    private final DatabaseClient db;
    private final Clock clock;

    public PaymentService(PaymentGateway gateway, IdempotentHandler idempotent, Outbox outbox, DatabaseClient db, Clock clock) {
        this.gateway = gateway;
        this.idempotent = idempotent;
        this.outbox = outbox;
        this.db = db;
        this.clock = clock;
    }

    public Mono<Void> authorize(MessageCodec.Envelope envelope, AuthorizePayment cmd) {
        return gateway.authorize(cmd.orderId(), cmd.amount())
                // Gateway down, circuit open, retries exhausted: decline rather than leave the order hanging.
                // shortcut: a real system would park the order and retry later instead of cancelling it
                .onErrorResume(e -> {
                    log.warn("Payment for order {} not authorized: {}", cmd.orderId(), e.toString());
                    return Mono.just(new PaymentGateway.Authorization(false, null, "Payment service unavailable"));
                })
                .flatMap(result -> idempotent.once(CONSUMER, envelope, record(cmd, result)
                        .then(outbox.append(result.approved()
                                ? new PaymentAuthorized(cmd.orderId(), result.reference())
                                : new PaymentDeclined(cmd.orderId(), result.declineReason())))));
    }

    /** Compensation: releases the authorization at the provider. */
    public Mono<Void> voidPayment(MessageCodec.Envelope envelope, VoidPayment cmd) {
        return db.sql("SELECT gateway_reference FROM payments WHERE order_id = :orderId AND status = 'AUTHORIZED'")
                .bind("orderId", cmd.orderId())
                .map(row -> row.get(0, String.class))
                .one()
                .flatMap(reference -> gateway.voidAuthorization(reference)
                        .then(idempotent.once(CONSUMER, envelope, db.sql(
                                        "UPDATE payments SET status = 'VOIDED', updated_at = :now WHERE order_id = :orderId")
                                .bind("now", clock.instant()).bind("orderId", cmd.orderId()).then()
                                .then(outbox.append(new PaymentVoided(cmd.orderId()))))));
    }

    private Mono<Void> record(AuthorizePayment cmd, PaymentGateway.Authorization result) {
        var spec = db.sql(INSERT)
                .bind("orderId", cmd.orderId())
                .bind("amount", cmd.amount().amount())
                .bind("currency", cmd.amount().currency())
                .bind("status", result.approved() ? "AUTHORIZED" : "DECLINED")
                .bind("now", clock.instant());
        spec = result.reference() == null ? spec.bindNull("reference", String.class) : spec.bind("reference", result.reference());
        spec = result.declineReason() == null ? spec.bindNull("reason", String.class) : spec.bind("reason", result.declineReason());
        return spec.then();
    }

    /** For tests and support tooling. */
    public Mono<String> status(UUID orderId) {
        return db.sql("SELECT status FROM payments WHERE order_id = :orderId").bind("orderId", orderId)
                .map(row -> row.get(0, String.class)).one();
    }
}
