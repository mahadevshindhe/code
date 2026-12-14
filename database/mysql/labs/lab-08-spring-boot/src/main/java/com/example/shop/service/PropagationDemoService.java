package com.example.shop.service;

import com.example.shop.domain.AuditEntry;
import com.example.shop.repo.AuditRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Each method demonstrates one @Transactional rule (topics 96, 97). See TransactionPropagationTest. */
@Service
public class PropagationDemoService {
    private final AuditRepository audit;
    private final AuditService auditService;

    public PropagationDemoService(AuditRepository audit, AuditService auditService) {
        this.audit = audit;
        this.auditService = auditService;
    }

    /** REQUIRES_NEW audit survives the outer rollback; the outer write does not. */
    @Transactional
    public void outerFailsAfterIndependentAudit(String tag) {
        auditService.recordIndependently(tag + ":audit");
        audit.save(new AuditEntry(tag + ":business"));
        throw new IllegalStateException("outer failure");
    }

    /** Checked exceptions COMMIT by default. */
    @Transactional
    public void checkedExceptionCommits(String tag) throws Exception {
        audit.save(new AuditEntry(tag));
        throw new Exception("checked");
    }

    @Transactional(rollbackFor = Exception.class)
    public void checkedExceptionWithRollbackFor(String tag) throws Exception {
        audit.save(new AuditEntry(tag));
        throw new Exception("checked");
    }

    /** Self-invocation bypasses the proxy: the REQUIRES_NEW below is ignored and rolls back with us. */
    @Transactional
    public void selfInvocationIgnoresAnnotation(String tag) {
        this.ownRequiresNew(tag);
        throw new IllegalStateException("outer failure");
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void ownRequiresNew(String tag) { audit.save(new AuditEntry(tag)); }

    /** Inner REQUIRED failure marks the shared transaction rollback-only; catching it does not help. */
    @Transactional
    public void catchInnerFailure(String tag) {
        audit.save(new AuditEntry(tag));
        try {
            auditService.recordAndFail(tag + ":inner");
        } catch (IllegalStateException ignored) {
            // swallowed, but the transaction is already rollback-only -> UnexpectedRollbackException at commit
        }
    }
}
