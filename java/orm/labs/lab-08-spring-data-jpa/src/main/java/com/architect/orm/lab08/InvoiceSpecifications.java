package com.architect.orm.lab08;

import java.math.BigDecimal;
import org.springframework.data.jpa.domain.Specification;

/** Composable predicates for search screens with optional filters. */
public final class InvoiceSpecifications {

    private InvoiceSpecifications() {
    }

    public static Specification<Invoice> hasStatus(Invoice.Status status) {
        return (invoice, query, cb) -> cb.equal(invoice.get("status"), status);
    }

    public static Specification<Invoice> amountAtLeast(BigDecimal minimum) {
        return (invoice, query, cb) -> cb.greaterThanOrEqualTo(invoice.get("amount"), minimum);
    }
}
