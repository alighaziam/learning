package io.prouzal.app.homework;

import io.prouzal.learning.application.EnrollmentAccessService;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class SharedStudentLessonControllerTest {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final EnrollmentAccessService enrollments = mock(EnrollmentAccessService.class);
    private final SharedStudentLessonController controller = new SharedStudentLessonController(jdbc, enrollments);
    private final String classId = UUID.randomUUID().toString();
    private final String submissionId = UUID.randomUUID().toString();

    @Test
    void cannotPublishWithoutPermissionConfirmation() {
        assertThatThrownBy(() -> controller.publish(classId, submissionId, false, authentication("teacher")))
                .isInstanceOf(ResponseStatusException.class);
        verifyNoInteractions(jdbc);
    }

    @Test
    void cannotPublishUnreviewedOrOtherClassSubmission() {
        when(jdbc.queryForObject(contains("s.REVIEWED_AT IS NOT NULL"), eq(Integer.class), eq(classId), eq("teacher"), eq(submissionId))).thenReturn(0);
        assertThatThrownBy(() -> controller.publish(classId, submissionId, true, authentication("teacher")))
                .isInstanceOf(ResponseStatusException.class);
        verify(jdbc, never()).update(contains("MERGE INTO SCHOOL_SHARED_STUDENT_LESSONS"), any(Object[].class));
    }

    @Test
    void learnerWithoutCourseAccessCannotReadSharedLessons() {
        String courseId = UUID.randomUUID().toString();
        when(enrollments.canAccess("learner", courseId)).thenReturn(false);
        assertThatThrownBy(() -> controller.list(courseId, authentication("learner")))
                .isInstanceOf(ResponseStatusException.class);
        verifyNoInteractions(jdbc);
    }

    private JwtAuthenticationToken authentication(String subject) {
        Jwt jwt = Jwt.withTokenValue("token").header("alg", "none").subject(subject)
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(300)).build();
        return new JwtAuthenticationToken(jwt);
    }
}
