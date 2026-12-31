package io.prouzal.app.homework;

import io.prouzal.learning.application.EnrollmentAccessService;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class HomeworkAttachmentControllerTest {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final EnrollmentAccessService enrollments = mock(EnrollmentAccessService.class);
    private final HomeworkAttachmentController controller = new HomeworkAttachmentController(jdbc, enrollments);
    private final String courseId = UUID.randomUUID().toString();
    private final String homeworkId = UUID.randomUUID().toString();

    @Test
    void rejectsLearnerWithoutCourseAccessBeforeDatabaseAccess() {
        when(enrollments.canAccess("learner-1", courseId)).thenReturn(false);
        assertThatThrownBy(() -> controller.upload(courseId, homeworkId,
                new MockMultipartFile("file", "answer.pdf", "application/pdf", "%PDF-1.7".getBytes()), auth("learner-1")))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode().value()).isEqualTo(404));
        verifyNoInteractions(jdbc);
    }

    @Test
    void rejectsSpoofedPdfEvenWhenClientClaimsPdfContentType() {
        when(enrollments.canAccess("learner-1", courseId)).thenReturn(true);
        when(jdbc.queryForObject(anyString(), eq(Integer.class), eq(homeworkId), eq(courseId))).thenReturn(1);
        when(jdbc.queryForObject(contains("SCHOOL_HOMEWORK_SUBMISSIONS"), eq(Integer.class), eq(homeworkId), eq("learner-1")))
                .thenReturn(1);courseId, homeworkId, file, auth("learner-1")))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode().value()).isEqualTo(415));
        verify(jdbc, never()).update(anyString(), any(Object[].class));
    }

    @Test
    void rejectsUnsupportedExtension() {
        when(enrollments.canAccess("learner-1", courseId)).thenReturn(true);
        when(jdbc.queryForObject(anyString(), eq(Integer.class), eq(homeworkId), eq(courseId))).thenReturn(1);
        when(jdbc.queryForObject(contains("SCHOOL_HOMEWORK_SUBMISSIONS"), eq(Integer.class), eq(homeworkId), eq("learner-1")))
                .thenReturn(1);oad(courseId, homeworkId, file, auth("learner-1")))
                .isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void rejectsSpoofedWebmWithoutChangingReviewedSubmission() {
        when(enrollments.canAccess("learner-1", courseId)).thenReturn(true);
        when(jdbc.queryForObject(anyString(), eq(Integer.class), eq(homeworkId), eq(courseId))).thenReturn(1);
        when(jdbc.queryForObject(contains("SCHOOL_HOMEWORK_SUBMISSIONS"), eq(Integer.class), eq(homeworkId), eq("learner-1")))
                .thenReturn(1);urseId, homeworkId, file, auth("learner-1")))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode().value()).isEqualTo(415));
        verify(jdbc, never()).update(anyString(), any(Object[].class));
    }

    @Test
    void rejectsAttachmentUntilLearnerHasSubmittedHomeworkAnswer() {
        when(enrollments.canAccess("learner-1", courseId)).thenReturn(true);
        when(jdbc.queryForObject(anyString(), eq(Integer.class), eq(homeworkId), eq(courseId))).thenReturn(1);
        when(jdbc.queryForObject(contains("SCHOOL_HOMEWORK_SUBMISSIONS"), eq(Integer.class), eq(homeworkId), eq("learner-1")))
                .thenReturn(1);
        var file = new MockMultipartFile("file", "answer.pdf", "application/pdf", "%PDF-1.7".getBytes());

        assertThatThrownBy(() -> controller.upload(courseId, homeworkId, file, auth("learner-1")))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode().value()).isEqualTo(409));
        verify(jdbc, never()).update(anyString(), any(Object[].class));
    }

    @Test
    void returnsNotFoundWhenLearnerHasNoAttachmentMetadata() {
        when(enrollments.canAccess("learner-1", courseId)).thenReturn(true);
        when(jdbc.queryForObject(anyString(), eq(Integer.class), eq(homeworkId), eq(courseId))).thenReturn(1);
        when(jdbc.query(anyString(), any(org.springframework.jdbc.core.RowMapper.class), any(Object[].class)))
                .thenReturn(java.util.List.of());

        assertThatThrownBy(() -> controller.metadataForLearner(courseId, homeworkId, auth("learner-1")))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode().value()).isEqualTo(404));
    }

    private static JwtAuthenticationToken auth(String subject) {
        var jwt = Jwt.withTokenValue("token").header("alg", "none").subject(subject)
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(60)).build();
        return new JwtAuthenticationToken(jwt);
    }
}
