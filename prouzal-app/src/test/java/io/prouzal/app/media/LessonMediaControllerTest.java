package io.prouzal.app.media;

import io.prouzal.content.api.dto.LessonResponse;
import io.prouzal.content.application.LessonCatalogService;
import io.prouzal.content.domain.model.LessonStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.nio.file.Path;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class LessonMediaControllerTest {
    @TempDir Path storage;
    private final LessonCatalogService lessons = mock(LessonCatalogService.class);
    private final String courseId = UUID.randomUUID().toString();
    private final String lessonId = UUID.randomUUID().toString();
    private final Instant now = Instant.now();
    private final LessonResponse lesson = new LessonResponse(
            lessonId, courseId, "Title", "title", "", "", 1,
            LessonStatus.DRAFT, now, now, 0);

    private LessonMediaController controller() {
        return new LessonMediaController(lessons, new FileSystemLessonMediaStorage(storage.toString()));
    }

    @Test
    void uploadsAndRetrievesRealBytesForTheSelectedLesson() throws Exception {
        when(lessons.get(courseId, lessonId)).thenReturn(lesson);
        var controller = controller();
        byte[] bytes = {(byte)137,80,78,71,13,10,26,10,1,2,3};
        var uploaded = controller.upload(courseId, lessonId, new MockMultipartFile("file", "image.png", "image/png", bytes));
        assertThat(uploaded.contentType()).isEqualTo("image/png");
        assertThat(controller.list(courseId, lessonId)).hasSize(1);
        assertThat(controller.get(courseId, lessonId, uploaded.name()).getBody().getInputStream().readAllBytes()).isEqualTo(bytes);
        assertThatThrownBy(() -> controller.get(courseId, lessonId, "../image.png")).isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void storesWebmAudioAndReturnsItsMediaType() throws Exception {
        when(lessons.get(courseId, lessonId)).thenReturn(lesson);
        var controller = controller();
        byte[] bytes = {26, 69, (byte)223, (byte)163, 1, 2, 3};
        var uploaded = controller.upload(courseId, lessonId, new MockMultipartFile("file", "lesson.webm", "audio/webm;codecs=opus", bytes));
        assertThat(uploaded.contentType()).isEqualTo("audio/webm");
        assertThat(controller.get(courseId, lessonId, uploaded.name()).getBody().getInputStream().readAllBytes()).isEqualTo(bytes);
    }

    @Test
    void rejectsOversizedMediaBeforeCallingStorage() throws Exception {
        when(lessons.get(courseId, lessonId)).thenReturn(lesson);
        LessonMediaStorage storage = mock(LessonMediaStorage.class);
        MultipartFile file = mock(MultipartFile.class);
        when(file.isEmpty()).thenReturn(false);
        when(file.getSize()).thenReturn(100L * 1024 * 1024 + 1);

        assertThatThrownBy(() -> new LessonMediaController(lessons, storage)
                .upload(courseId, lessonId, file))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode().value()).isEqualTo(400));
        verifyNoInteractions(storage);
    }

    @Test
    void rejectsMalformedCourseAndLessonIdsBeforeCatalogLookup() {
        LessonMediaStorage storage = mock(LessonMediaStorage.class);
        var controller = new LessonMediaController(lessons, storage);

        assertThatThrownBy(() -> controller.list("../course", lessonId)).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> controller.list(courseId, "../lesson")).isInstanceOf(ResponseStatusException.class);
        verifyNoInteractions(lessons, storage);
    }

    @Test
    void rejectsUnsupportedContentAndFilesForOtherLessons() {
        when(lessons.get(courseId, lessonId)).thenReturn(lesson);
        when(lessons.get(courseId, "missing")).thenThrow(new ResponseStatusException(
                org.springframework.http.HttpStatus.NOT_FOUND));
        var controller = controller();
        var executable = new MockMultipartFile("file", "image.png", "image/png", "not an image".getBytes());
        assertThatThrownBy(() -> controller.upload(courseId, lessonId, executable)).isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode().value()).isEqualTo(415));
        assertThatThrownBy(() -> controller.list(courseId, "missing")).isInstanceOf(ResponseStatusException.class);
    }
}
