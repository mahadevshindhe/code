package com.example.gateway.payment;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Short transactions only: no connection is held while the provider is called. */
@Repository
public class PaymentStore {

    public record Settlement(LocalDate day, String currency, long payments, BigDecimal total) {
    }

    private static final String SELECT = """
            select id, subject, idempotency_key, request_hash, order_id, amount, currency, status, in_progress
            from payment\s""";

    private final JdbcClient jdbc;

    public PaymentStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    Optional<Payment> findByKey(String subject, String key) {
        return jdbc.sql(SELECT + "where subject = :subject and idempotency_key = :key")
                .param("subject", subject).param("key", key).query(Payment.class).optional();
    }

    Optional<Payment> findOwned(String id, String subject) {
        return jdbc.sql(SELECT + "where id = :id and subject = :subject")
                .param("id", id).param("subject", subject).query(Payment.class).optional();
    }

    /** @return false if another request has already claimed the idempotency key */
    @Transactional
    boolean insert(Payment payment) {
        int inserted = jdbc.sql("""
                        insert into payment (id, subject, idempotency_key, request_hash, order_id, amount, currency,
                                             status, in_progress)
                        values (:id, :subject, :key, :hash, :order, :amount, :currency, 'PENDING', true)
                        on conflict (subject, idempotency_key) do nothing""")
                .param("id", payment.id()).param("subject", payment.subject())
                .param("key", payment.idempotencyKey()).param("hash", payment.requestHash())
                .param("order", payment.orderId()).param("amount", payment.amount())
                .param("currency", payment.currency()).update();
        if (inserted == 1) {
            audit(payment.id(), Payment.Status.PENDING, "request");
        }
        return inserted == 1;
    }

    /** Only a pending payment can be completed, so a late result never overwrites a final one. */
    @Transactional
    void complete(String id, Payment.Status status, String source) {
        int updated = jdbc.sql("""
                        update payment set status = :status, in_progress = false, updated_at = now()
                        where id = :id and status = 'PENDING'""")
                .param("status", status.name()).param("id", id).update();
        if (updated == 1) {
            audit(id, status, source);
        }
    }

    /** The request has ended without a result. From now on the key returns PENDING instead of 409. */
    void markUnknown(String id) {
        jdbc.sql("update payment set in_progress = false, updated_at = now() where id = :id and status = 'PENDING'")
                .param("id", id).update();
    }

    /** Includes payments still marked as in progress: their request died with the process. */
    List<Payment> pendingFor(Duration age) {
        return jdbc.sql(SELECT + """
                        where status = 'PENDING' and updated_at <= now() - :seconds * interval '1 second'
                        order by updated_at limit 100""")
                .param("seconds", age.toSeconds()).query(Payment.class).list();
    }

    List<Settlement> settlements() {
        return jdbc.sql("""
                        select (updated_at at time zone 'UTC')::date as day, currency, count(*) as payments,
                               sum(amount) as total
                        from payment where status = 'CAPTURED' group by 1, 2 order by 1 desc, 2 limit 100""")
                .query(Settlement.class).list();
    }

    private void audit(String paymentId, Payment.Status status, String source) {
        jdbc.sql("insert into payment_audit (payment_id, status, source) values (:id, :status, :source)")
                .param("id", paymentId).param("status", status.name()).param("source", source).update();
    }
}
