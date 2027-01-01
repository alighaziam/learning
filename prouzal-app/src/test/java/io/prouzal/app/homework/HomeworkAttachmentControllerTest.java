package io.prouzal.app.homework;

import io.prouzal.learning.application.EnrollmentAccessService;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.multipart.MultipartFile;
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
        stubHomeworkAndSubmission(1);
        var file = new MockMultipartFile("file", "answer.pdf", "application/pdf", "not a pdf".getBytes());
        assertThatThrownBy(() -> controller.upload(courseId, homeworkId, file, auth("learner-1")))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode().value()).isEqualTo(415));
        verify(jdbc, never()).update(anyString(), any(Object[].class));
    }

    @Test
    void rejectsUnsupportedExtension() {
        stubHomeworkAndSubmission(1);
        var file = new MockMultipartFile("file", "answer.exe", "application/octet-stream", new byte[]{1,2,3});
        assertThatThrownBy(() -> controller.upload(courseId, homeworkId, file, auth("learner-1")))
                .isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void rejectsSpoofedWebmWithoutChangingReviewedSubmission() {
        stubHomeworkAndSubmission(1);
        var file = new MockMultipartFile("file", "lesson.webm", "video/webm", "not a video".getBytes());
        assertThatThrownBy(() -> controller.upload(courseId, homeworkId, file, auth("learner-1")))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode().value()).isEqualTo(415));
        verify(jdbc, never()).update(anyString(), any(Object[].class));
    }

    @Test
    void rejectsAttachmentUntilLearnerHasSubmittedHomeworkAnswer() {
        stubHomeworkAndSubmission(0);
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

    private void stubHomeworkAndSubmission(int submissionCount) {
        when(enrollments.canAccess("learner-1", courseId)).thenReturn(true);
        when(jdbc.queryForObject(anyString(), eq(Integer.class), eq(homeworkId), eq(courseId))).thenReturn(1);
        when(jdbc.queryForObject(contains("SCHOOL_HOMEWORK_SUBMISSIONS"), eq(Integer.class), eq(homeworkId), eq("learner-1")))
                .thenReturn(submissionCount);
    }

    private static JwtAuthenticationToken auth(String subject) {
        var jwt = Jwt.withTokenValue("token").header("alg", "none").subject(subject)
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(60)).build();
        return new JwtAuthenticationToken(jwt);
    }

    @Test
    void allPersonalAttachmentEndpointsRequireLearnerRole() throws Exception {
        assertLearnerOnly("upload", String.class, String.class, MultipartFile.class, JwtAuthenticationToken.class);
        assertLearnerOnly("learnerAttachments", String.class, JwtAuthenticationToken.class);
        assertLearnerOnly("metadataForLearner", String.class, String.class, JwtAuthenticationToken.class);
        assertLearnerOnly("downloadForLearner", String.class, String.class, JwtAuthenticationToken.class);
        assertLearnerOnly("deleteForLearner", String.class, String.class, JwtAuthenticationToken.class);
    }

    private void assertLearnerOnly(String method, Class<?>... parameterTypes) throws Exception {
        var secured = HomeworkAttachmentController.class.getMethod(method, parameterTypes)
                .getAnnotation(PreAuthorize.class);
        assertThat(secured).isNotNull();
        assertThat(secured.value()).isEqualTo("hasRole('LEARNER')");
    }

}
