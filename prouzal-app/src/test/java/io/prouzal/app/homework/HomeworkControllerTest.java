package io.prouzal.app.homework;

import io.prouzal.catalog.application.CourseCatalogService;
import io.prouzal.learning.application.EnrollmentAccessService;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.server.ResponseStatusException;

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
        var jwt = Jwt.withTokenValue("token").header("alg", "none").subject("student").issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(60)).build();
        assertThatThrownBy(() -> controller.learnerList(courseId, new JwtAuthenticationToken(jwt)))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode().value()).isEqualTo(404));
        verifyNoInteractions(jdbc);
    }

    @Test
    void rejectsInvalidCourseWithoutDatabaseAccess() {
        assertThatThrownBy(() -> controller.learnerList("invalid", null)).isInstanceOf(ResponseStatusException.class);
        verifyNoInteractions(courses, enrollments, jdbc);
    }
}
