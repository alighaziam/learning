package io.prouzal.app.academic;

import io.prouzal.kernel.audit.AuditService;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class LearnerAttendanceReadAuditRecorderTest {
    @Test
    void recordsOnlyLearnerAndPaginationMetadata() {
        AuditService audit = mock(AuditService.class);
        LearnerAttendanceReadAuditRecorder recorder = new LearnerAttendanceReadAuditRecorder(audit);

        recorder.recordRead("learner-subject", 2, 20, 5);

        verify(audit).record("learner-subject", "LEARNER_ATTENDANCE_VIEWED",
                "LEARNER_ATTENDANCE", "SELF", "SUCCESS", null,
                "page=2;size=20;items=5");
    }
}
