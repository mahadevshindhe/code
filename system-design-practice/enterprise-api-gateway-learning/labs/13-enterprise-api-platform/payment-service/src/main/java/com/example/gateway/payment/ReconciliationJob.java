package com.example.gateway.payment;

import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Asks the provider about payments without a known result. Several instances may do this at the
 * same time: the lookup changes nothing, and only the first update of a pending payment succeeds.
 */
@Component
public class ReconciliationJob {

    private static final Logger log = LoggerFactory.getLogger(ReconciliationJob.class);

    private final PaymentStore store;
    private final PaymentProvider provider;
    private final Duration minimumAge;

    /** @param minimumAge far above the provider timeout, so that no running request is judged too early */
    public ReconciliationJob(PaymentStore store, PaymentProvider provider,
            @Value("${lab.reconciliation.minimum-age}") Duration minimumAge) {
        this.store = store;
        this.provider = provider;
        this.minimumAge = minimumAge;
    }

    @Scheduled(fixedDelayString = "${lab.reconciliation.interval}", initialDelayString = "${lab.reconciliation.interval}")
    public void reconcile() {
        for (Payment payment : store.pendingFor(minimumAge)) {
            provider.lookUp(payment).ifPresent(status -> {
                store.complete(payment.id(), status, "reconciliation");
                log.info("Payment {} reconciled as {}", payment.id(), status);
            });
        }
    }
}
