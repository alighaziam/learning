package io.prouzal.app.homework;

import io.prouzal.catalog.application.CourseCatalogService;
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
    private final TeacherHomeworkController controller = new TeacherHomeworkController(jdbc, courses);
    private final String courseId = UUID.randomUUID().toString();
    private final String homeworkId = UUID.randomUUID().toString();

    @Test
    void teacherCannotListHomeworkForUnassignedCourse() {
        when(courses.isPublished(courseId)).thenReturn(true);
        when(jdbc.queryForObject(contains("SCHOOL_CLASSROOM_COURSES"), eq(Integer.class), eq(courseId), eq("teacher-1")))
                .thenReturn(0);

        assertThatThrownBy(() -> controller.homework(courseId, authentication("teacher-1")))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void rejectsInvalidCourseIdBeforeCallingDependencies() {
        assertThatThrownBy(() -> controller.homework("bad-id", authentication("teacher-1")))
                .isInstanceOf(ResponseStatusException.class);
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

    private static JwtAuthenticationToken authentication(String subject) {
        var jwt = Jwt.withTokenValue("token").header("alg", "none").subject(subject)
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(60)).build();
        return new JwtAuthenticationToken(jwt);
    }
}
