package io.prouzal.app.academic;

import io.prouzal.kernel.audit.AuditService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Records learner access to their own attendance without storing attendance details. */
@Service
public class LearnerAttendanceReadAuditRecorder {
    private final AuditService audit;

    public LearnerAttendanceReadAuditRecorder(AuditService audit) {
        this.audit = audit;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordRead(String learner, int page, int size, int itemCount) {
        audit.record(learner, "LEARNER_ATTENDANCE_VIEWED", "LEARNER_ATTENDANCE",
                "SELF", "SUCCESS", null,
                "page=" + page + ";size=" + size + ";items=" + itemCount);
    }
}
