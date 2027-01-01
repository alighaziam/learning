package io.prouzal.app.academic;

import io.prouzal.kernel.audit.AuditService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Records sensitive teacher gradebook reads independently from the read-only
 * request transaction. Only resource metadata is stored; learner PII and search
 * terms are deliberately excluded.
 */
@Service
public class TeacherGradebookAuditRecorder {
    private final AuditService audit;

    public TeacherGradebookAuditRecorder(AuditService audit) {
        this.audit = audit;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordRead(String actor, String action, String entityType, String entityId, String details) {
        audit.record(actor, action, entityType, entityId, "SUCCESS", null, details);
    }
}
