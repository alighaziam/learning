package io.prouzal.assessment.api;

import io.prouzal.kernel.audit.AuditService;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class LearnerAssessmentReadAuditRecorderTest {
    @Test
    void recordsAttemptAndListAccessWithoutAnswersOrFeedback() {
        AuditService audit = mock(AuditService.class);
        LearnerAssessmentReadAuditRecorder recorder = new LearnerAssessmentReadAuditRecorder(audit);

        recorder.recordAttemptRead("learner", "attempt-id", "LEARNER_ASSESSMENT_ATTEMPT_REVIEWED");
        recorder.recordAttemptsListRead("learner", 1, 20, 3);

        verify(audit).record("learner", "LEARNER_ASSESSMENT_ATTEMPT_REVIEWED",
                "ASSESSMENT_ATTEMPT", "attempt-id", "SUCCESS", null, "scope=owned-attempt");
        verify(audit).record("learner", "LEARNER_ASSESSMENT_ATTEMPTS_VIEWED",
                "ASSESSMENT_ATTEMPT_LIST", "SELF", "SUCCESS", null,
                "page=1;size=20;items=3");
    }
}
