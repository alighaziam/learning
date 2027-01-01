package io.prouzal.app.academic;

import io.prouzal.kernel.audit.AuditService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Records access to class attendance without copying learner identities or attendance notes. */
@Service
public class TeacherAttendanceReadAuditRecorder {
    private final AuditService audit;

    public TeacherAttendanceReadAuditRecorder(AuditService audit) {
        this.audit = audit;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordRead(String teacher, String classroomId, String courseId, String date, int itemCount) {
        audit.record(teacher, "TEACHER_ATTENDANCE_VIEWED", "ATTENDANCE_REGISTER",
                classroomId, "SUCCESS", null,
                "courseId=" + courseId + ";date=" + date + ";learners=" + itemCount);
    }
}
