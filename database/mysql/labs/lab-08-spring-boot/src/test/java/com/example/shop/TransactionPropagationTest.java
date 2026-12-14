package com.example.shop;

import com.example.shop.repo.AuditRepository;
import com.example.shop.service.AuditService;
import com.example.shop.service.PropagationDemoService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.UnexpectedRollbackException;

import static org.assertj.core.api.Assertions.*;

/** Topics 96, 97: @Transactional rules that bite in production. */
class TransactionPropagationTest extends AbstractMySqlIT {

    @Autowired PropagationDemoService demo;
    @Autowired AuditService auditService;
    @Autowired AuditRepository audit;

    @Test
    void requiresNewCommitsEvenWhenTheOuterTransactionRollsBack() {
        assertThatThrownBy(() -> demo.outerFailsAfterIndependentAudit("t1")).isInstanceOf(IllegalStateException.class);
        assertThat(audit.countByMessage("t1:audit")).isEqualTo(1);     // separate transaction: kept
        assertThat(audit.countByMessage("t1:business")).isZero();      // outer transaction: rolled back
    }

    @Test
    void checkedExceptionsCommitByDefault() {
        assertThatThrownBy(() -> demo.checkedExceptionCommits("checked")).isInstanceOf(Exception.class);
        assertThat(audit.countByMessage("checked")).isEqualTo(1);      // surprise: committed
    }

    @Test
    void rollbackForMakesCheckedExceptionsRollBack() {
        assertThatThrownBy(() -> demo.checkedExceptionWithRollbackFor("rb")).isInstanceOf(Exception.class);
        assertThat(audit.countByMessage("rb")).isZero();
    }

    @Test
    void selfInvocationBypassesTheProxy() {
        assertThatThrownBy(() -> demo.selfInvocationIgnoresAnnotation("self")).isInstanceOf(IllegalStateException.class);
        // REQUIRES_NEW was ignored (this.method() is not a proxy call), so the write rolled back with the outer tx
        assertThat(audit.countByMessage("self")).isZero();
    }

    @Test
    void swallowingAnInnerFailureStillRollsBackTheSharedTransaction() {
        assertThatThrownBy(() -> demo.catchInnerFailure("swallow")).isInstanceOf(UnexpectedRollbackException.class);
        assertThat(audit.countByMessage("swallow")).isZero();
    }

    @Test
    void mandatoryRequiresAnExistingTransaction() {
        assertThatThrownBy(() -> auditService.recordMandatory("m")).isInstanceOf(IllegalTransactionStateException.class);
        tx.executeWithoutResult(s -> auditService.recordMandatory("m"));
        assertThat(audit.countByMessage("m")).isEqualTo(1);
    }
}
