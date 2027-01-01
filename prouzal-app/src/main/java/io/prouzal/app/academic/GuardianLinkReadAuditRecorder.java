package io.prouzal.app.academic;

import io.prouzal.kernel.audit.AuditService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Records access to guardian relationships without copying linked identities into audit details. */
@Service
public class GuardianLinkReadAuditRecorder {
    private final AuditService audit;

    public GuardianLinkReadAuditRecorder(AuditService audit) {
        this.audit = audit;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordRead(String actor, String action, String scope, int itemCount) {
        audit.record(actor, action, "GUARDIAN_LINK_COLLECTION", "SELF", "SUCCESS", null,
                "scope=" + scope + ";items=" + itemCount);
    }
}
