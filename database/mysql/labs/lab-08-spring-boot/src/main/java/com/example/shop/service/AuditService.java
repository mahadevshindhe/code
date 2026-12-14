package com.example.shop.service;

import com.example.shop.domain.AuditEntry;
import com.example.shop.repo.AuditRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** A separate bean, so calls to it go through the transactional proxy (topic 97). */
@Service
public class AuditService {
    private final AuditRepository audit;

    public AuditService(AuditRepository audit) { this.audit = audit; }

    @Transactional(propagation = Propagation.REQUIRES_NEW)     // own transaction, own connection
    public void recordIndependently(String message) { audit.save(new AuditEntry(message)); }

    @Transactional                                             // REQUIRED: joins the caller's transaction
    public void recordAndFail(String message) {
        audit.save(new AuditEntry(message));
        throw new IllegalStateException("inner failure");
    }

    @Transactional(propagation = Propagation.MANDATORY)        // must be called inside a transaction
    public void recordMandatory(String message) { audit.save(new AuditEntry(message)); }
}
