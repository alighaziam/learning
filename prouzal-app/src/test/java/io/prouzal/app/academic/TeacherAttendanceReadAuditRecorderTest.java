package io.prouzal.app.academic;

import io.prouzal.kernel.audit.AuditService;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class TeacherAttendanceReadAuditRecorderTest {
    @Test
    void recordsClassAndDateWithoutLearnerIdentityOrAttendanceNotes() {
        AuditService audit = mock(AuditService.class);
        TeacherAttendanceReadAuditRecorder recorder = new TeacherAttendanceReadAuditRecorder(audit);

        recorder.recordRead("teacher-subject", "classroom-id", "course-id", "2026-12-31", 18);

        verify(audit).record("teacher-subject", "TEACHER_ATTENDANCE_VIEWED",
                "ATTENDANCE_REGISTER", "classroom-id", "SUCCESS", null,
                "courseId=course-id;date=2026-12-31;learners=18");
    }
}
