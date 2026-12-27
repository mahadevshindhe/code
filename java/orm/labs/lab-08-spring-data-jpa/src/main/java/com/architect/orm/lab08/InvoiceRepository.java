package com.architect.orm.lab08;

import java.math.BigDecimal;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

public interface InvoiceRepository extends JpaRepository<Invoice, Long>, JpaSpecificationExecutor<Invoice> {

    record InvoiceRow(String number, BigDecimal amount) {
    }

    /** Runs a second count query to know the total. */
    Page<Invoice> findPageByStatus(Invoice.Status status, Pageable pageable);

    /** Fetches one extra row instead of counting: cheaper, but no total. */
    Slice<Invoice> findSliceByStatus(Invoice.Status status, Pageable pageable);

    /** Record projection: selects two columns, loads no entity. */
    List<InvoiceRow> findRowsByStatusOrderByNumber(Invoice.Status status);

    /** Native SQL bypasses @TenantId: this returns every tenant's rows. */
    @Query(value = "select count(*) from invoice", nativeQuery = true)
    long countAcrossAllTenants();
}
