package io.prouzal.learning.api;

import io.prouzal.learning.api.dto.EnrollmentPageResponse;
import io.prouzal.learning.api.dto.EnrollmentResponse;
import io.prouzal.learning.api.dto.LessonProgressResponse;
import io.prouzal.learning.api.dto.RecordLessonProgressRequest;
import io.prouzal.learning.application.LearningService;
import io.prouzal.learning.application.MathGamePracticeService;
import io.prouzal.learning.domain.model.EnrollmentStatus;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class LearningControllerTest {

    private final LearningService service = mock(LearningService.class);
    private final MathGamePracticeService games = mock(MathGamePracticeService.class);
    private final LearningController controller = new LearningController(service, games);

    @Test
    void restrictsCurrentLearnerOperationsToLearnerRole() {
        assertThat(LearningController.class.getAnnotation(PreAuthorize.class).value()).isEqualTo("hasRole('LEARNER')");
    }

    @Test
    void enrollsInCourseWithOptionalOffering() {
        var expected = enrollment("enrollment-1");
        when(service.enroll("course-1", "offering-1")).thenReturn(expected);

        assertThat(controller.enroll("course-1", "offering-1")).isSameAs(expected);

        verify(service).enroll("course-1", "offering-1");
        verifyNoMoreInteractions(service);
    }

    @Test
    void enrollsInCourseWithoutOfferingWhenOmitted() {
        var expected = enrollment("enrollment-1");
        when(service.enroll("course-1", null)).thenReturn(expected);

        assertThat(controller.enroll("course-1", null)).isSameAs(expected);

        verify(service).enroll("course-1", null);
        verifyNoMoreInteractions(service);
    }

    @Test
    void searchesCurrentLearnerEnrollmentsWithFiltersAndSorting() {
        var expected = new EnrollmentPageResponse(List.of(), 1, 10, 11, 2);
        when(service.search(EnrollmentStatus.ACTIVE, "java", 1, 10,
                "updatedAt", Sort.Direction.ASC)).thenReturn(expected);

        assertThat(controller.search(EnrollmentStatus.ACTIVE, "java", 1, 10,
                "updatedAt", Sort.Direction.ASC)).isSameAs(expected);

        verify(service).search(EnrollmentStatus.ACTIVE, "java", 1, 10,
                "updatedAt", Sort.Direction.ASC);
        verifyNoMoreInteractions(service);
    }

    @Test
    void getsEnrollmentByIdentifier() {
        var expected = enrollment("enrollment-1");
        when(service.get("enrollment-1")).thenReturn(expected);

        assertThat(controller.get("enrollment-1")).isSameAs(expected);

        verify(service).get("enrollment-1");
        verifyNoMoreInteractions(service);
    }

    @Test
    void cancelsEnrollmentByIdentifier() {
        var expected = enrollment("enrollment-1");
        when(service.cancel("enrollment-1")).thenReturn(expected);

        assertThat(controller.cancel("enrollment-1")).isSameAs(expected);

        verify(service).cancel("enrollment-1");
        verifyNoMoreInteractions(service);
    }

    @Test
    void recordsLessonProgressForEnrollment() {
        var request = new RecordLessonProgressRequest("lesson-1", 125, true);
        var expected = new LessonProgressResponse("lesson-1", true, 125,
                Instant.parse("2026-01-02T00:00:00Z"));
        when(service.record("enrollment-1", request)).thenReturn(expected);

        assertThat(controller.record("enrollment-1", request)).isSameAs(expected);

        verify(service).record("enrollment-1", request);
        verifyNoMoreInteractions(service);
    }

    @Test
    void listsLessonProgressForEnrollment() {
        var expected = List.of(new LessonProgressResponse("lesson-1", true, 125,
                Instant.parse("2026-01-02T00:00:00Z")));
        when(service.progress("enrollment-1")).thenReturn(expected);

        assertThat(controller.progress("enrollment-1")).isSameAs(expected);

        verify(service).progress("enrollment-1");
        verifyNoMoreInteractions(service);
    }

    @Test
    void recordsMathGameResultForCurrentLearner() {
        var request = new io.prouzal.learning.api.dto.RecordMathGameSessionRequest(3, 8, 95);
        var expected = new io.prouzal.learning.api.dto.MathGameSessionResponse(
                "game-1", 3, 8, 95, Instant.parse("2026-01-02T00:00:00Z"));
        when(games.record(request)).thenReturn(expected);

        assertThat(controller.recordMathGame(request)).isSameAs(expected);

        verify(games).record(request);
        verifyNoMoreInteractions(games);
    }

    @Test
    void listsMathGameHistoryWithPagination() {
        var expected = new io.prouzal.learning.api.dto.MathGameSessionPageResponse(List.of(), 1, 10, 11, 2);
        when(games.history(1, 10)).thenReturn(expected);

        assertThat(controller.mathGameHistory(1, 10)).isSameAs(expected);

        verify(games).history(1, 10);
        verifyNoMoreInteractions(games);
    }

    private EnrollmentResponse enrollment(String id) {
        var now = Instant.parse("2026-01-02T00:00:00Z");
        return new EnrollmentResponse(id, "course-1", "offering-1",
                EnrollmentStatus.ACTIVE, "lesson-1", 1, now, now, 0);
    }
}
