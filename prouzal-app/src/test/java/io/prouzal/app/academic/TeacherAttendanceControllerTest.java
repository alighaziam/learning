package io.prouzal.app.academic;

import io.prouzal.kernel.audit.AuditService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class TeacherAttendanceControllerTest {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final AuditService audit = mock(AuditService.class);
    private final TeacherAttendanceController controller = new TeacherAttendanceController(jdbc, audit);
    private final String classId = UUID.randomUUID().toString();
    private final String courseId = UUID.randomUUID().toString();

    @Test
    void rejectsInvalidClassIdBeforeDatabaseAccess() {
        assertThatThrownBy(() -> controller.getAttendance("invalid", courseId, LocalDate.now(), authentication("teacher-1")))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
        verifyNoInteractions(jdbc);
    }

    @Test
    void teacherCannotAccessClassTheyDoNotTeach() {
        when(jdbc.queryForObject(contains("MEMBER_ROLE='TEACHER'"), eq(Integer.class), eq(classId), eq("teacher-1")))
                .thenReturn(0);
        assertThatThrownBy(() -> controller.getAttendance(classId, courseId, LocalDate.now(), authentication("teacher-1")))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
        verify(jdbc, never()).query(contains("SCHOOL_ATTENDANCE_SESSIONS"), any(org.springframework.jdbc.core.RowMapper.class), any(Object[].class));
    }

    @Test
    void auditsAuthorizedAttendanceReadsWithoutLearnerDetails() {
        TeacherAttendanceReadAuditRecorder readAudit = mock(TeacherAttendanceReadAuditRecorder.class);
        TeacherAttendanceController audited = new TeacherAttendanceController(jdbc, audit, readAudit);
        LocalDate date = LocalDate.of(2026, 12, 31);
        when(jdbc.queryForObject(anyString(), eq(Integer.class), any(Object[].class))).thenReturn(1);
        when(jdbc.query(startsWith("SELECT ID FROM SCHOOL_ATTENDANCE_SESSIONS"),
                any(org.springframework.jdbc.core.RowMapper.class), any(Object[].class)))
                .thenReturn(List.of("session-1"));
        when(jdbc.query(startsWith("SELECT m.USER_SUBJECT"),
                any(org.springframework.jdbc.core.RowMapper.class), any(Object[].class)))
                .thenReturn(List.of(new TeacherAttendanceController.AttendanceEntry(
                        "learner-secret", "ABSENT", "private note", Instant.parse("2026-12-31T09:00:00Z"))));

        var result = audited.getAttendance(classId, courseId, date, authentication("teacher-1"));

        assertThat(result.learners()).hasSize(1);
        verify(readAudit).recordRead("teacher-1", classId, courseId, date.toString(), 1);
    }

    @Test
    void teacherCannotRecordAttendanceForCourseNotAssignedToClass() {
        when(jdbc.queryForObject(contains("MEMBER_ROLE='TEACHER'"), eq(Integer.class), eq(classId), eq("teacher-1")))
                .thenReturn(1);
        when(jdbc.queryForObject(contains("SCHOOL_CLASSROOM_COURSES"), eq(Integer.class), eq(classId), eq(courseId)))
                .thenReturn(0);
        var request = new TeacherAttendanceController.SaveAttendance(courseId, LocalDate.now(),
                List.of(new TeacherAttendanceController.AttendanceMark("learner-1", "PRESENT", null)));

        assertThatThrownBy(() -> controller.saveAttendance(classId, request, authentication("teacher-1")))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
        verify(jdbc, never()).update(startsWith("MERGE INTO SCHOOL_ATTENDANCE_SESSIONS"), any(Object[].class));
    }

    @Test
    void rejectsFutureAttendanceDate() {
        when(jdbc.queryForObject(contains("MEMBER_ROLE='TEACHER'"), eq(Integer.class), eq(classId), eq("teacher-1")))
                .thenReturn(1);
        when(jdbc.queryForObject(contains("SCHOOL_CLASSROOM_COURSES"), eq(Integer.class), eq(classId), eq(courseId)))
                .thenReturn(1);
        var request = new TeacherAttendanceController.SaveAttendance(courseId, LocalDate.now().plusDays(1),
                List.of(new TeacherAttendanceController.AttendanceMark("learner-1", "PRESENT", null)));

        assertThatThrownBy(() -> controller.saveAttendance(classId, request, authentication("teacher-1")))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
        verify(jdbc, never()).update(startsWith("MERGE INTO SCHOOL_ATTENDANCE_SESSIONS"), any(Object[].class));
    }

    @Test
    void recordsSuccessfulAttendanceChangesInTheBusinessTransaction() throws NoSuchMethodException {
        when(jdbc.queryForObject(anyString(), eq(Integer.class), any(Object[].class))).thenReturn(1);
        when(jdbc.update(anyString(), any(Object[].class))).thenReturn(1);
        when(jdbc.query(startsWith("SELECT ID FROM SCHOOL_ATTENDANCE_SESSIONS"),
                any(org.springframework.jdbc.core.RowMapper.class), any(Object[].class)))
                .thenReturn(List.of("session-1"));
        when(jdbc.query(startsWith("SELECT m.USER_SUBJECT"),
                any(org.springframework.jdbc.core.RowMapper.class), any(Object[].class)))
                .thenReturn(List.of(new TeacherAttendanceController.AttendanceEntry(
                        "learner-1", "PRESENT", null, Instant.parse("2027-01-01T00:00:00Z"))));
        var request = new TeacherAttendanceController.SaveAttendance(courseId, LocalDate.now(),
                List.of(new TeacherAttendanceController.AttendanceMark("learner-1", "PRESENT", null)));

        var result = controller.saveAttendance(classId, request, authentication("teacher-1"));

        assertThat(result.sessionId()).isEqualTo("session-1");
        verify(audit).record("teacher-1", "TEACHER_ATTENDANCE_RECORDED", "ATTENDANCE_REGISTER", classId,
                "SUCCESS", null, "courseId=" + courseId + ";date=" + request.date() + ";records=1");
        assertThat(TeacherAttendanceController.class.getMethod("saveAttendance", String.class,
                TeacherAttendanceController.SaveAttendance.class, JwtAuthenticationToken.class)
                .getAnnotation(Transactional.class)).isNotNull();
    }

    private static JwtAuthenticationToken authentication(String subject) {
        var jwt = Jwt.withTokenValue("token").header("alg", "none").subject(subject)
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(60)).build();
        return new JwtAuthenticationToken(jwt);
    }
}
