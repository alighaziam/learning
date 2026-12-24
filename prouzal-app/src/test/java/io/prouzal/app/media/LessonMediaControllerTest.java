package io.prouzal.app.media;

import io.prouzal.content.infrastructure.persistence.entity.LessonEntity;
import io.prouzal.content.infrastructure.persistence.repository.LessonRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.nio.file.Path;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class LessonMediaControllerTest {
    @TempDir Path storage;
    private final LessonRepository lessons = mock(LessonRepository.class);
    private final String courseId = UUID.randomUUID().toString();
    private final LessonEntity lesson = new LessonEntity(courseId, "Title", "title", "", "", 1, Instant.now());

    private LessonMediaController controller() {
        return new LessonMediaController(lessons, new FileSystemLessonMediaStorage(storage.toString()));
    }

    @Test
    void uploadsAndRetrievesRealBytesForTheSelectedLesson() throws Exception {
        when(lessons.findByIdAndCourseId(lesson.getId(), courseId)).thenReturn(Optional.of(lesson));
        var controller = controller();
        byte[] bytes = {(byte)137,80,78,71,13,10,26,10,1,2,3};
        var uploaded = controller.upload(courseId, lesson.getId(), new MockMultipartFile("file", "image.png", "image/png", bytes));
        assertThat(uploaded.contentType()).isEqualTo("image/png");
        assertThat(controller.list(courseId, lesson.getId())).hasSize(1);
        assertThat(controller.get(courseId, lesson.getId(), uploaded.name()).getBody().getInputStream().readAllBytes()).isEqualTo(bytes);
        assertThatThrownBy(() -> controller.get(courseId, lesson.getId(), "../image.png")).isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void storesWebmAudioAndReturnsItsMediaType() throws Exception {
        when(lessons.findByIdAndCourseId(lesson.getId(), courseId)).thenReturn(Optional.of(lesson));
        var controller = controller();
        byte[] bytes = {26, 69, (byte)223, (byte)163, 1, 2, 3};
        var uploaded = controller.upload(courseId, lesson.getId(), new MockMultipartFile("file", "lesson.webm", "audio/webm;codecs=opus", bytes));
        assertThat(uploaded.contentType()).isEqualTo("audio/webm");
        assertThat(controller.get(courseId, lesson.getId(), uploaded.name()).getBody().getInputStream().readAllBytes()).isEqualTo(bytes);
    }

    @Test
    void rejectsUnsupportedContentAndFilesForOtherLessons() {
        when(lessons.findByIdAndCourseId(lesson.getId(), courseId)).thenReturn(Optional.of(lesson));
        var controller = controller();
        var executable = new MockMultipartFile("file", "image.png", "image/png", "not an image".getBytes());
        assertThatThrownBy(() -> controller.upload(courseId, lesson.getId(), executable)).isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode().value()).isEqualTo(415));
        assertThatThrownBy(() -> controller.list(courseId, UUID.randomUUID().toString())).isInstanceOf(ResponseStatusException.class);
    }
}
