package io.prouzal.assessment.api;

import io.prouzal.kernel.audit.AuditService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Records administrative access to assessment definitions without copying question content. */
@Service
public class AdminAssessmentReadAuditRecorder {
    private final AuditService audit;

    public AdminAssessmentReadAuditRecorder(AuditService audit) {
        this.audit = audit;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordSearch(String administrator, int page, int size, int itemCount) {
        audit.record(administrator, "ADMIN_ASSESSMENT_SEARCH_VIEWED", "ASSESSMENT_LIST",
                "ALL", "SUCCESS", null, "page=" + page + ";size=" + size + ";items=" + itemCount);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordAssessmentRead(String administrator, String assessmentId) {
        audit.record(administrator, "ADMIN_ASSESSMENT_VIEWED", "ASSESSMENT",
                assessmentId, "SUCCESS", null, "scope=assessment-definition");
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordQuestionsRead(String administrator, String assessmentId,
                                    int page, int size, int itemCount) {
        audit.record(administrator, "ADMIN_ASSESSMENT_QUESTIONS_VIEWED", "ASSESSMENT",
                assessmentId, "SUCCESS", null,
                "scope=question-list;page=" + page + ";size=" + size + ";items=" + itemCount);
    }
}
