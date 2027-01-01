package io.prouzal.app.learning;

import io.prouzal.kernel.audit.AuditService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Records learner access to their own gradebook without storing grades or course data. */
@Service
public class LearnerGradebookAuditRecorder {
    private final AuditService audit;

    public LearnerGradebookAuditRecorder(AuditService audit) {
        this.audit = audit;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordRead(String learnerSubject, int page, int size, int itemCount) {
        audit.record(learnerSubject, "LEARNER_GRADEBOOK_VIEWED", "LEARNER_GRADEBOOK",
                "SELF", "SUCCESS", null,
                "page=" + page + ";size=" + size + ";items=" + itemCount);
    }
}
