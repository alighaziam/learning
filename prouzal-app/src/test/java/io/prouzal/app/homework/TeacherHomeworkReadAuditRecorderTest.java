package io.prouzal.app.homework;

import io.prouzal.kernel.audit.AuditService;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class TeacherHomeworkReadAuditRecorderTest {
    @Test
    void recordsOnlyResourceAndPaginationMetadataForSubmissionRead() {
        AuditService audit = mock(AuditService.class);
        TeacherHomeworkReadAuditRecorder recorder = new TeacherHomeworkReadAuditRecorder(audit);

        recorder.recordSubmissionsRead("teacher-subject", "homework-id", "classroom-id", 2, 20, 7);

        verify(audit).record("teacher-subject", "TEACHER_HOMEWORK_SUBMISSIONS_VIEWED",
                "HOMEWORK", "homework-id", "SUCCESS", null,
                "classroomId=classroom-id;page=2;size=20;items=7");
    }
}
