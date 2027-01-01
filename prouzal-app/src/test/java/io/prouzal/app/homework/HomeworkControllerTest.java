package io.prouzal.app.homework;

import io.prouzal.catalog.application.CourseCatalogService;
import io.prouzal.learning.application.EnrollmentAccessService;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class HomeworkControllerTest {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final CourseCatalogService courses = mock(CourseCatalogService.class);
    private final EnrollmentAccessService enrollments = mock(EnrollmentAccessService.class);
    private final HomeworkController controller = new HomeworkController(jdbc, courses, enrollments);
    private final String courseId = UUID.randomUUID().toString();

    @Test
    void rejectsUnenrolledLearnerBeforeReadingHomework() {
        when(courses.isPublished(courseId)).thenReturn(true);
        var jwt = jwt("student");
        assertThatThrownBy(() -> controller.learnerList(courseId, jwt))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode().value()).isEqualTo(404));
        verifyNoInteractions(jdbc);
    }

    @Test
    void rejectsInvalidCourseWithoutDatabaseAccess() {
        assertThatThrownBy(() -> controller.learnerList("invalid", null)).isInstanceOf(ResponseStatusException.class);
        verifyNoInteractions(courses, enrollments, jdbc);
    }

    @Test
    void rejectsReviewWhenScoreExceedsMaximum() {
        var request = new HomeworkController.ReviewSubmission(new BigDecimal("11"), new BigDecimal("10"), "Good work");
        assertThatThrownBy(() -> controller.review(UUID.randomUUID().toString(), UUID.randomUUID().toString(), request, jwt("teacher")))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode().value()).isEqualTo(400));
        verifyNoInteractions(jdbc);
    }

    @Test
    void rejectsReviewWithoutReviewerIdentity() {
        var request = new HomeworkController.ReviewSubmission(new BigDecimal("8"), new BigDecimal("10"), "Good work");
        assertThatThrownBy(() -> controller.review(UUID.randomUUID().toString(), UUID.randomUUID().toString(), request, null))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode().value()).isEqualTo(401));
        verifyNoInteractions(jdbc);
    }

    private static JwtAuthenticationToken jwt(String subject) {
        var token = Jwt.withTokenValue("token").header("alg", "none").subject(subject).issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(60)).build();
        return new JwtAuthenticationToken(token);
    }

    @Test
    void personalHomeworkEndpointsRequireLearnerRole() throws Exception {
        assertLearnerOnly("learnerList", String.class, JwtAuthenticationToken.class);
        assertLearnerOnly("submit", String.class, String.class,
                HomeworkController.SubmitHomework.class, JwtAuthenticationToken.class);
        assertLearnerOnly("submitStudioLesson", String.class, String.class,
                HomeworkController.StudioLesson.class, JwtAuthenticationToken.class);
    }

    private void assertLearnerOnly(String method, Class<?>... parameterTypes) throws Exception {
        var secured = HomeworkController.class.getMethod(method, parameterTypes)
                .getAnnotation(PreAuthorize.class);
        assertThat(secured).isNotNull();
        assertThat(secured.value()).isEqualTo("hasRole('LEARNER')");
    }

}
