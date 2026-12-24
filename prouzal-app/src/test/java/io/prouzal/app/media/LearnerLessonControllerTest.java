package io.prouzal.app.media;

import io.prouzal.catalog.application.CourseCatalogService;
import io.prouzal.content.domain.model.LessonStatus;
import io.prouzal.content.infrastructure.persistence.entity.LessonEntity;
import io.prouzal.content.infrastructure.persistence.repository.LessonRepository;
import io.prouzal.content.infrastructure.persistence.specification.LessonSpecifications;
import io.prouzal.learning.application.EnrollmentAccessService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.server.ResponseStatusException;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class LearnerLessonControllerTest {
    @TempDir Path storage;
    private final EnrollmentAccessService enrollments = mock(EnrollmentAccessService.class);
    private final CourseCatalogService courses = mock(CourseCatalogService.class);
    private final LessonRepository lessons = mock(LessonRepository.class);
    private final String courseId = UUID.randomUUID().toString();
    private final LessonEntity lesson = new LessonEntity(courseId, "Title", "title", "Summary", "Body", 1, Instant.now());
    private final JwtAuthenticationToken learner = new JwtAuthenticationToken(Jwt.withTokenValue("token").header("alg", "none").subject("learner").build());

    @Test
    void returnsOnlyPublishedLessonsInServerSidePagesForAnEnrolledLearner() {
        var controller = new LearnerLessonController(enrollments, courses, lessons, storage.toString());
        lesson.changeStatus(LessonStatus.PUBLISHED, Instant.now());
        when(courses.isPublished(courseId)).thenReturn(true);
        when(enrollments.canAccess("learner", courseId)).thenReturn(true);
        when(lessons.findAll(any(Specification.class), any(PageRequest.class)))
                .thenReturn(new PageImpl<>(List.of(lesson), PageRequest.of(0, 10,
                        Sort.by(Sort.Direction.ASC, "order").and(Sort.by("id"))), 1));

        var result = controller.lessons(courseId, "title", 0, 10, learner);

        assertThat(result.items()).hasSize(1);
        assertThat(result.items().getFirst().title()).isEqualTo("Title");
        assertThat(result.totalElements()).isEqualTo(1);
        verify(lessons).findAll(any(Specification.class), any(PageRequest.class));
    }

    @Test
    void rejectsInvalidPageSizeAndLearnersWithoutCourseAccess() {
        var controller = new LearnerLessonController(enrollments, courses, lessons, storage.toString());
        when(courses.isPublished(courseId)).thenReturn(true);
        when(enrollments.canAccess("learner", courseId)).thenReturn(true);
        assertThatThrownBy(() -> controller.lessons(courseId, null, 0, 101, learner))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode().value()).isEqualTo(400));
        when(enrollments.canAccess("learner", courseId)).thenReturn(false);
        assertThatThrownBy(() -> controller.lessons(courseId, null, 0, 20, learner))
                .isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void onlyEnrolledLearnersCanReadMediaFromPublishedLessons() throws Exception {
        var controller = new LearnerLessonController(enrollments, courses, lessons, storage.toString());
        when(courses.isPublished(courseId)).thenReturn(true);
        when(lessons.findByIdAndCourseId(lesson.getId(), courseId)).thenReturn(Optional.of(lesson));
        when(enrollments.canAccess("learner", courseId)).thenReturn(true);
        assertThatThrownBy(() -> controller.media(courseId, lesson.getId(), learner)).isInstanceOf(ResponseStatusException.class);
        lesson.changeStatus(LessonStatus.PUBLISHED, Instant.now());
        Path directory = Files.createDirectories(storage.resolve(courseId).resolve(lesson.getId()));
        String name = UUID.randomUUID() + ".png";
        byte[] bytes = {1, 2, 3};
        Files.write(directory.resolve(name), bytes);
        assertThat(controller.media(courseId, lesson.getId(), learner)).extracting(LearnerLessonController.Media::name).containsExactly(name);
        assertThat(controller.file(courseId, lesson.getId(), name, learner).getBody().getInputStream().readAllBytes()).isEqualTo(bytes);
        assertThatThrownBy(() -> controller.file(courseId, lesson.getId(), "../" + name, learner)).isInstanceOf(ResponseStatusException.class);
        when(enrollments.canAccess("learner", courseId)).thenReturn(false);
        assertThatThrownBy(() -> controller.file(courseId, lesson.getId(), name, learner)).isInstanceOf(ResponseStatusException.class);
        when(enrollments.canAccess("learner", courseId)).thenReturn(true);
        when(courses.isPublished(courseId)).thenReturn(false);
        assertThatThrownBy(() -> controller.media(courseId, lesson.getId(), learner)).isInstanceOf(ResponseStatusException.class);
    }
}
