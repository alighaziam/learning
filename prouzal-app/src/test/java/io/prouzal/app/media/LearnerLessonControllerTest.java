package io.prouzal.app.media;

import io.prouzal.catalog.application.CourseCatalogService;
import io.prouzal.content.api.dto.LessonPageResponse;
import io.prouzal.content.api.dto.LessonResponse;
import io.prouzal.content.application.LessonCatalogService;
import io.prouzal.content.domain.model.LessonStatus;
import io.prouzal.learning.application.EnrollmentAccessService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.server.ResponseStatusException;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class LearnerLessonControllerTest {
    @TempDir Path storage;
    private final EnrollmentAccessService enrollments = mock(EnrollmentAccessService.class);
    private final CourseCatalogService courses = mock(CourseCatalogService.class);
    private final LessonCatalogService lessons = mock(LessonCatalogService.class);
    private final String courseId = UUID.randomUUID().toString();
    private final String lessonId = UUID.randomUUID().toString();
    private final JwtAuthenticationToken learner = new JwtAuthenticationToken(
            Jwt.withTokenValue("token").header("alg", "none").subject("learner").build());

    private LearnerLessonController controller() {
        return new LearnerLessonController(enrollments, courses, lessons,
                new FileSystemLessonMediaStorage(storage.toString()));
    }

    @Test
    void returnsOnlyPublishedLessonsInServerSidePagesForAnEnrolledLearner() {
        when(courses.isPublished(courseId)).thenReturn(true);
        when(enrollments.canAccess("learner", courseId)).thenReturn(true);
        when(lessons.searchPublished(courseId, "title", 0, 10)).thenReturn(
                new LessonPageResponse(List.of(new LessonResponse(lessonId, courseId, "Title", "title",
                        "Summary", "Body", 1, LessonStatus.PUBLISHED, Instant.now(), Instant.now(), 0)),
                        0, 10, 1, 1));

        var result = controller().lessons(courseId, "title", 0, 10, learner);

        assertThat(result.items()).hasSize(1);
        assertThat(result.items().getFirst().title()).isEqualTo("Title");
        assertThat(result.totalElements()).isEqualTo(1);
        verify(lessons).searchPublished(courseId, "title", 0, 10);
    }

    @Test
    void rejectsInvalidPageSizeAndLearnersWithoutCourseAccess() {
        when(courses.isPublished(courseId)).thenReturn(true);
        when(enrollments.canAccess("learner", courseId)).thenReturn(true);
        assertThatThrownBy(() -> controller().lessons(courseId, null, 0, 101, learner))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode().value()).isEqualTo(400));
        when(enrollments.canAccess("learner", courseId)).thenReturn(false);
        assertThatThrownBy(() -> controller().lessons(courseId, null, 0, 20, learner))
                .isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void onlyEnrolledLearnersCanReadMediaFromPublishedLessons() throws Exception {
        when(courses.isPublished(courseId)).thenReturn(true);
        when(enrollments.canAccess("learner", courseId)).thenReturn(true);
        when(lessons.isPublished(courseId, lessonId)).thenReturn(false);
        assertThatThrownBy(() -> controller().media(courseId, lessonId, learner))
                .isInstanceOf(ResponseStatusException.class);

        when(lessons.isPublished(courseId, lessonId)).thenReturn(true);
        Path directory = Files.createDirectories(storage.resolve(courseId).resolve(lessonId));
        String name = UUID.randomUUID() + ".png";
        byte[] bytes = {1, 2, 3};
        Files.write(directory.resolve(name), bytes);
        assertThat(controller().media(courseId, lessonId, learner))
                .extracting(LearnerLessonController.Media::name).containsExactly(name);
        assertThat(controller().file(courseId, lessonId, name, learner).getBody().getInputStream().readAllBytes())
                .isEqualTo(bytes);
        assertThatThrownBy(() -> controller().file(courseId, lessonId, "../" + name, learner))
                .isInstanceOf(ResponseStatusException.class);

        when(enrollments.canAccess("learner", courseId)).thenReturn(false);
        assertThatThrownBy(() -> controller().file(courseId, lessonId, name, learner))
                .isInstanceOf(ResponseStatusException.class);
        when(enrollments.canAccess("learner", courseId)).thenReturn(true);
        when(courses.isPublished(courseId)).thenReturn(false);
        assertThatThrownBy(() -> controller().media(courseId, lessonId, learner))
                .isInstanceOf(ResponseStatusException.class);
    }
}
