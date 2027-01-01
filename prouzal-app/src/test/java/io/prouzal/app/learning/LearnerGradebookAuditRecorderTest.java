package io.prouzal.app.learning;

import io.prouzal.kernel.audit.AuditService;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class LearnerGradebookAuditRecorderTest {
    @Test
    void recordsOnlyLearnerAndPaginationMetadata() {
        AuditService audit = mock(AuditService.class);
        LearnerGradebookAuditRecorder recorder = new LearnerGradebookAuditRecorder(audit);

        recorder.recordRead("learner-subject", 1, 10, 4);

        verify(audit).record("learner-subject", "LEARNER_GRADEBOOK_VIEWED",
                "LEARNER_GRADEBOOK", "SELF", "SUCCESS", null,
                "page=1;size=10;items=4");
    }
}
