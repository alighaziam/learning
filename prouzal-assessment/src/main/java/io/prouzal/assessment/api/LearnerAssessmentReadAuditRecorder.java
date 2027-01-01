package io.prouzal.assessment.api;

import io.prouzal.kernel.audit.AuditService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Records access to a learner's own assessment attempts without copying answers or feedback. */
@Service
public class LearnerAssessmentReadAuditRecorder {
    private final AuditService audit;

    public LearnerAssessmentReadAuditRecorder(AuditService audit) {
        this.audit = audit;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordAttemptRead(String learner, String attemptId, String action) {
        audit.record(learner, action, "ASSESSMENT_ATTEMPT",
                attemptId, "SUCCESS", null, "scope=owned-attempt");
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordAttemptsListRead(String learner, int page, int size, int itemCount) {
        audit.record(learner, "LEARNER_ASSESSMENT_ATTEMPTS_VIEWED", "ASSESSMENT_ATTEMPT_LIST",
                "SELF", "SUCCESS", null,
                "page=" + page + ";size=" + size + ";items=" + itemCount);
    }
}
