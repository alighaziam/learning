package io.prouzal.app.learning;

import io.prouzal.kernel.audit.AuditService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Records access to learner progress without duplicating learner-level data in audit details. */
@Service
public class LearnerProgressReadAuditRecorder {
    private final AuditService audit;

    public LearnerProgressReadAuditRecorder(AuditService audit) {
        this.audit = audit;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(String actor, String action, String entityType, String entityId, String details) {
        audit.record(actor, action, entityType, entityId, "SUCCESS", null, details);
    }
}
