package io.prouzal.app.homework;

import io.prouzal.kernel.audit.AuditService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Records access to student submissions without copying student identifiers,
 * submitted answers, grades, or teacher feedback into audit details.
 */
@Service
public class TeacherHomeworkReadAuditRecorder {
    private final AuditService audit;

    public TeacherHomeworkReadAuditRecorder(AuditService audit) {
        this.audit = audit;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordSubmissionsRead(String teacher, String homeworkId, String classId,
                                      int page, int size, int itemCount) {
        audit.record(teacher, "TEACHER_HOMEWORK_SUBMISSIONS_VIEWED", "HOMEWORK",
                homeworkId, "SUCCESS", null,
                "classroomId=" + classId + ";page=" + page + ";size=" + size + ";items=" + itemCount);
    }
}
