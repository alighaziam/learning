package io.prouzal.app.learning;

import io.prouzal.kernel.audit.AuditService;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class LearnerProgressReadAuditRecorderTest {
    @Test
    void recordsOnlyScopeAndPaginationMetadata() {
        AuditService audit = mock(AuditService.class);
        LearnerProgressReadAuditRecorder recorder = new LearnerProgressReadAuditRecorder(audit);

        recorder.record("teacher-subject", "TEACHER_CLASS_MATH_PROGRESS_VIEWED",
                "CLASSROOM_LEARNER_PROGRESS", "classroom-id", "page=0;size=20;total=8");

        verify(audit).record("teacher-subject", "TEACHER_CLASS_MATH_PROGRESS_VIEWED",
                "CLASSROOM_LEARNER_PROGRESS", "classroom-id", "SUCCESS", null,
                "page=0;size=20;total=8");
    }
}
