package io.prouzal.app.academic;

import io.prouzal.kernel.audit.AuditService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Persists guardian access to learner overview data independently of the
 * read-only request. The linked relationship ID is used instead of learner
 * identity or any learner data in audit details.
 */
@Service
public class GuardianOverviewAuditRecorder {
    private final AuditService audit;

    public GuardianOverviewAuditRecorder(AuditService audit) {
        this.audit = audit;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordRead(String guardianSubject, String guardianLinkId) {
        audit.record(guardianSubject, "GUARDIAN_LEARNER_OVERVIEW_VIEWED",
                "GUARDIAN_LINK", guardianLinkId, "SUCCESS", null, "scope=learner-overview");
    }
}
