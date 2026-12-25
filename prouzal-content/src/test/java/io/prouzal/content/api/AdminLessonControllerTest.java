package io.prouzal.content.api;

import io.prouzal.content.api.dto.LessonPageResponse;
import io.prouzal.content.api.dto.LessonRequest;
import io.prouzal.content.api.dto.LessonResponse;
import io.prouzal.content.application.LessonCatalogService;
import io.prouzal.content.domain.model.LessonStatus;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class AdminLessonControllerTest {

    private final LessonCatalogService service = mock(LessonCatalogService.class);
    private final AdminLessonController controller = new AdminLessonController(service);
    private final LessonRequest request = new LessonRequest(
            "Introduction", "introduction", "Summary", "Lesson body", 1);

    @Test
    void searchesLessonsWithinCourseWithAllFiltersAndSorting() {
        var expected = new LessonPageResponse(List.of(), 1, 10, 11, 2);
        when(service.search("course-1", "intro", LessonStatus.PUBLISHED,
                1, 10, "title", Sort.Direction.DESC)).thenReturn(expected);

        var result = controller.search("course-1", "intro", LessonStatus.PUBLISHED,
                1, 10, "title", Sort.Direction.DESC);

        assertThat(result).isSameAs(expected);
        verify(service).search("course-1", "intro", LessonStatus.PUBLISHED,
                1, 10, "title", Sort.Direction.DESC);
        verifyNoMoreInteractions(service);
    }

    @Test
    void retrievesLessonUsingBothCourseAndLessonIdentifiers() {
        var expected = lesson("lesson-1");
        when(service.get("course-1", "lesson-1")).thenReturn(expected);

        var result = controller.get("course-1", "lesson-1");

        assertThat(result).isSameAs(expected);
        verify(service).get("course-1", "lesson-1");
        verifyNoMoreInteractions(service);
    }

    @Test
    void createsLessonInsideRequestedCourse() {
        var expected = lesson("lesson-2");
        when(service.create("course-1", request)).thenReturn(expected);

        var result = controller.create("course-1", request);

        assertThat(result).isSameAs(expected);
        verify(service).create("course-1", request);
        verifyNoMoreInteractions(service);
    }

    @Test
    void updatesLessonInsideRequestedCourse() {
        var expected = lesson("lesson-1");
        when(service.update("course-1", "lesson-1", request)).thenReturn(expected);

        var result = controller.update("course-1", "lesson-1", request);

        assertThat(result).isSameAs(expected);
        verify(service).update("course-1", "lesson-1", request);
        verifyNoMoreInteractions(service);
    }

    @Test
    void changesLessonStatusWithinRequestedCourse() {
        var expected = lesson("lesson-1");
        when(service.changeStatus("course-1", "lesson-1", LessonStatus.PUBLISHED)).thenReturn(expected);

        var result = controller.status("course-1", "lesson-1", LessonStatus.PUBLISHED);

        assertThat(result).isSameAs(expected);
        verify(service).changeStatus("course-1", "lesson-1", LessonStatus.PUBLISHED);
        verifyNoMoreInteractions(service);
    }

    @Test
    void archivesLessonWithinRequestedCourse() {
        controller.archive("course-1", "lesson-1");

        verify(service).archive("course-1", "lesson-1");
        verifyNoMoreInteractions(service);
    }

    @Test
    void requiresAdminRoleAtControllerBoundary() {
        assertThat(AdminLessonController.class.getAnnotation(PreAuthorize.class).value())
                .isEqualTo("hasRole('ADMIN')");
    }

    private LessonResponse lesson(String id) {
        var now = Instant.parse("2026-01-02T00:00:00Z");
        return new LessonResponse(id, "course-1", "Introduction", "introduction",
                "Summary", "Lesson body", 1, LessonStatus.DRAFT, now, now, 0);
    }
}
