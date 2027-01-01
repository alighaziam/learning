package io.prouzal.app.admin;

import io.prouzal.kernel.audit.AuditService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class IdentityAdminAuditRecorder {

    private final AuditService audit;

    public IdentityAdminAuditRecorder(AuditService audit) {
        this.audit = audit;
    }

    /**
     * The intent is committed before calling the external identity provider. If
     * the process stops during the remote call, this record remains available
     * for reconciliation instead of pretending the local DB and IdP share a
     * transaction.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordIntent(String actor, String action, String entityId) {
        audit.record(actor, action, "IDENTITY", entityId, "SUCCESS", null, "phase=INTENT");
    }

    /**
     * Outcome is committed independently after the remote call. A missing
     * outcome paired with an intent indicates an operation requiring review.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordOutcome(String actor, String action, String entityId, boolean success) {
        audit.record(actor, action, "IDENTITY", entityId, success ? "SUCCESS" : "FAILURE",
                null, success ? "phase=OUTCOME" : "phase=OUTCOME; externalOperation=FAILED_OR_PARTIAL");
    }
}
