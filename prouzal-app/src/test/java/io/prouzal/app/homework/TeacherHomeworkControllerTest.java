package io.prouzal.app.homework;

import io.prouzal.catalog.application.CourseCatalogService;
import io.prouzal.notification.application.NotificationCommandService;
import io.prouzal.kernel.audit.AuditService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class TeacherHomeworkControllerTest {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final CourseCatalogService courses = mock(CourseCatalogService.class);
    private final NotificationCommandService notifications = mock(NotificationCommandService.class);
    private final AuditService audit = mock(AuditService.class);
    private final TeacherHomeworkController controller = new TeacherHomeworkController(jdbc, courses, notifications, audit);
    private final String courseId = UUID.randomUUID().toString();
    private final String homeworkId = UUID.randomUUID().toString();

    @Test
    void teacherCanCreateHomeworkForAssignedPublishedCourse() {
        when(courses.isPublished(courseId)).thenReturn(true);
        when(jdbc.queryForObject(contains("SCHOOL_CLASSROOM_COURSES"), eq(Integer.class), eq(courseId), eq("teacher-1")))
                .thenReturn(1);
        when(jdbc.update(contains("INSERT INTO SCHOOL_HOMEWORK"), any(Object[].class))).thenReturn(1);
        when(jdbc.queryForList(contains("SCHOOL_CLASSROOM_MEMBERS"), eq(String.class), eq(courseId))).thenReturn(java.util.List.of("learner-1"));
        var request = new TeacherHomeworkController.CreateHomework("  تمرین اول  ", "  شرح تمرین  ", null);

        var result = controller.createHomework(courseId, request, authentication("teacher-1"));

        assertThat(result.courseId()).isEqualTo(courseId);
        assertThat(result.title()).isEqualTo("تمرین اول");
        assertThat(result.description()).isEqualTo("شرح تمرین");
        verify(jdbc).update(contains("INSERT INTO SCHOOL_HOMEWORK"), any(Object[].class));
        verify(notifications).requestInApp(eq("learner-1"), eq("homework.created"), eq("تکلیف جدید: تمرین اول"),
                eq("یک تکلیف جدید برای شما ثبت شده است."), startsWith("homework-created:"));
        verify(audit).record("teacher-1", "TEACHER_HOMEWORK_CREATED", "HOMEWORK", result.id(),
                "SUCCESS", null, "courseId=" + courseId);
    }

    @Test
    void teacherCannotCreateHomeworkForUnassignedCourse() {
        when(courses.isPublished(courseId)).thenReturn(true);
        when(jdbc.queryForObject(contains("SCHOOL_CLASSROOM_COURSES"), eq(Integer.class), eq(courseId), eq("teacher-1")))
                .thenReturn(0);
        var request = new TeacherHomeworkController.CreateHomework("تمرین", "شرح", null);

        assertThatThrownBy(() -> controller.createHomework(courseId, request, authentication("teacher-1")))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
        verify(jdbc, never()).update(contains("INSERT INTO SCHOOL_HOMEWORK"), any(Object[].class));
    }

    @Test
    void teacherCannotCreateHomeworkForUnpublishedCourse() {
        when(courses.isPublished(courseId)).thenReturn(false);
        var request = new TeacherHomeworkController.CreateHomework("تمرین", "شرح", null);

        assertThatThrownBy(() -> controller.createHomework(courseId, request, authentication("teacher-1")))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
        verifyNoInteractions(jdbc);
    }

    @Test
    void submissionsAreFilteredBySelectedClassAndAuditedWithoutStudentContent() {
        String classId = UUID.randomUUID().toString();
        TeacherHomeworkReadAuditRecorder readAudit = mock(TeacherHomeworkReadAuditRecorder.class);
        TeacherHomeworkController auditedController = new TeacherHomeworkController(
                jdbc, courses, notifications, audit, readAudit);
        when(jdbc.queryForObject(contains("cc.CLASSROOM_ID=?"), eq(Long.class),
                eq(homeworkId), eq(classId), eq("teacher-1"))).thenReturn(25L);
        when(jdbc.query(contains("cc.CLASSROOM_ID=?"), any(org.springframework.jdbc.core.RowMapper.class),
                eq(homeworkId), eq(classId), eq("teacher-1"), eq(10L), eq(10)))
                .thenReturn(java.util.List.of());
        var result = auditedController.submissions(homeworkId, classId, 1, 10, authentication("teacher-1"));
        assertThat(result.totalElements()).isEqualTo(25);
        verify(jdbc).query(contains("cc.CLASSROOM_ID=?"), any(org.springframework.jdbc.core.RowMapper.class),
                eq(homeworkId), eq(classId), eq("teacher-1"), eq(10L), eq(10));
        verify(readAudit).recordSubmissionsRead("teacher-1", homeworkId, classId, 1, 10, 0);
    }

    @Test
    void teacherCannotListHomeworkForUnassignedCourse() {
        when(courses.isPublished(courseId)).thenReturn(true);
        when(jdbc.queryForObject(contains("SCHOOL_CLASSROOM_COURSES"), eq(Integer.class), eq(courseId), eq("teacher-1")))
                .thenReturn(0);

        assertThatThrownBy(() -> controller.homework(courseId, 0, 20, authentication("teacher-1")))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void rejectsInvalidCourseIdBeforeCallingDependencies() {
        assertThatThrownBy(() -> controller.homework("bad-id", 0, 20, authentication("teacher-1")))
                .isInstanceOf(ResponseStatusException.class);
        verifyNoInteractions(jdbc, courses);
    }

    @Test
    void rejectsInvalidPagination() {
        assertThatThrownBy(() -> controller.homework(courseId, -1, 20, authentication("teacher-1")))
                .isInstanceOfSatisfying(ResponseStatusException.class, error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
        assertThatThrownBy(() -> controller.submissions(homeworkId, UUID.randomUUID().toString(), 0, 101, authentication("teacher-1")))
                .isInstanceOfSatisfying(ResponseStatusException.class, error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
        verifyNoInteractions(jdbc, courses);
    }

    @Test
    void rejectsReviewWhenScoreExceedsMaximum() {
        var request = new TeacherHomeworkController.ReviewSubmission(new BigDecimal("12"), new BigDecimal("10"), "Review");
        assertThatThrownBy(() -> controller.review(homeworkId, UUID.randomUUID().toString(), request, authentication("teacher-1")))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
        verifyNoInteractions(jdbc);
    }

    @Test
    void rejectsReviewWithoutTeacherIdentity() {
        var request = new TeacherHomeworkController.ReviewSubmission(new BigDecimal("8"), new BigDecimal("10"), "Review");
        assertThatThrownBy(() -> controller.review(homeworkId, UUID.randomUUID().toString(), request, null))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED));
        verifyNoInteractions(jdbc);
    }

    @Test
    void reviewUpdateIsScopedToTeacherClassAndLearnerMembership() {
        String submissionId = UUID.randomUUID().toString();
        var request = new TeacherHomeworkController.ReviewSubmission(new BigDecimal("8"), new BigDecimal("10"), "Good");
        when(jdbc.update(contains("SCHOOL_CLASSROOM_COURSES"), any(Object[].class))).thenReturn(0);

        assertThatThrownBy(() -> controller.review(homeworkId, submissionId, request, authentication("teacher-1")))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
        verify(jdbc).update(contains("SCHOOL_CLASSROOM_COURSES"), any(Object[].class));
        verify(jdbc, never()).queryForObject(anyString(), any(org.springframework.jdbc.core.RowMapper.class), any(Object[].class));
    }

    @Test
    void auditsSuccessfulSubmissionReviewWithoutCopyingScoreOrFeedback() {
        String submissionId = UUID.randomUUID().toString();
        var request = new TeacherHomeworkController.ReviewSubmission(new BigDecimal("8"), new BigDecimal("10"), "Private feedback");
        var expected = new TeacherHomeworkController.Submission(submissionId, "learner-1", "answer",
                Instant.parse("2027-01-01T00:00:00Z"), new BigDecimal("8"), new BigDecimal("10"),
                "Private feedback", Instant.parse("2027-01-01T01:00:00Z"), "teacher-1");
        when(jdbc.update(contains("SCHOOL_CLASSROOM_COURSES"), any(Object[].class))).thenReturn(1);
        when(jdbc.queryForObject(contains("SELECT ID,LEARNER_SUBJECT"), any(org.springframework.jdbc.core.RowMapper.class),
                eq(submissionId))).thenReturn(expected);

        var result = controller.review(homeworkId, submissionId, request, authentication("teacher-1"));

        assertThat(result).isSameAs(expected);
        verify(audit).record("teacher-1", "TEACHER_HOMEWORK_SUBMISSION_REVIEWED", "HOMEWORK_SUBMISSION",
                submissionId, "SUCCESS", null, "homeworkId=" + homeworkId);
    }

    private static JwtAuthenticationToken authentication(String subject) {
        var jwt = Jwt.withTokenValue("token").header("alg", "none").subject(subject)
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(60)).build();
        return new JwtAuthenticationToken(jwt);
    }
}
