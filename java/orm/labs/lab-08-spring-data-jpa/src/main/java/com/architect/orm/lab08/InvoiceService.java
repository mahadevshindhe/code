package com.architect.orm.lab08;

import java.math.BigDecimal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InvoiceService {

    private final InvoiceRepository invoices;

    public InvoiceService(InvoiceRepository invoices) {
        this.invoices = invoices;
    }

    @Transactional
    public Long issue(String number, BigDecimal amount) {
        return invoices.save(new Invoice(number, amount)).getId();
    }

    /** No save(): the entity is managed inside the transaction, so dirty checking writes the change. */
    @Transactional
    public void pay(Long id) {
        invoices.findById(id).orElseThrow().pay();
    }
}
