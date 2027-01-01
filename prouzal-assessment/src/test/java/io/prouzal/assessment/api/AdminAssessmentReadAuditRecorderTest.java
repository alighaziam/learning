package io.prouzal.assessment.api;

import io.prouzal.kernel.audit.AuditService;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class AdminAssessmentReadAuditRecorderTest {
    @Test
    void recordsOnlyResourceAndPaginationMetadata() {
        AuditService audit = mock(AuditService.class);
        AdminAssessmentReadAuditRecorder recorder = new AdminAssessmentReadAuditRecorder(audit);

        recorder.recordSearch("admin", 1, 10, 4);
        recorder.recordAssessmentRead("admin", "assessment-id");
        recorder.recordQuestionsRead("admin", "assessment-id", 2, 15, 3);

        verify(audit).record("admin", "ADMIN_ASSESSMENT_SEARCH_VIEWED", "ASSESSMENT_LIST",
                "ALL", "SUCCESS", null, "page=1;size=10;items=4");
        verify(audit).record("admin", "ADMIN_ASSESSMENT_VIEWED", "ASSESSMENT",
                "assessment-id", "SUCCESS", null, "scope=assessment-definition");
        verify(audit).record("admin", "ADMIN_ASSESSMENT_QUESTIONS_VIEWED", "ASSESSMENT",
                "assessment-id", "SUCCESS", null,
                "scope=question-list;page=2;size=15;items=3");
    }
}
