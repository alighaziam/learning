package io.prouzal.app.homework;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

class LessonStudioTranscriptionControllerTest {
    private final LessonStudioTranscriptionController controller = new LessonStudioTranscriptionController();

    @Test
    void rejectsEmptyAudioBeforeStartingPython() {
        var file = new MockMultipartFile("file", "empty.wav", "audio/wav", new byte[0]);
        var exception = assertThrows(ResponseStatusException.class, () -> controller.transcribe(file));
        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
    }

    @Test
    void rejectsAudioLargerThanTenMegabytes() {
        var file = new MockMultipartFile("file", "large.wav", "audio/wav", new byte[10 * 1024 * 1024 + 1]);
        var exception = assertThrows(ResponseStatusException.class, () -> controller.transcribe(file));
        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
    }
}
