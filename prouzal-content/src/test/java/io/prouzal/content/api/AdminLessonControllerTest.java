package io.prouzal.content.api;

import io.prouzal.content.api.dto.LessonPageResponse;
import io.prouzal.content.api.dto.LessonRequest;
import io.prouzal.content.api.dto.LessonResponse;
import io.prouzal.content.application.LessonCatalogService;
import io.prouzal.content.domain.model.LessonStatus;
import io.prouzal.kernel.audit.AuditService;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class AdminLessonControllerTest {

    private final LessonCatalogService service = mock(LessonCatalogService.class);
    private final AuditService audit = mock(AuditService.class);
    private final AdminLessonController controller = new AdminLessonController(service, audit);
    private final UsernamePasswordAuthenticationToken administrator =
            new UsernamePasswordAuthenticationToken("admin-subject", "n/a");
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
        verifyNoInteractions(audit);
        verifyNoMoreInteractions(service);
    }

    @Test
    void retrievesLessonUsingBothCourseAndLessonIdentifiers() {
        var expected = lesson("lesson-1");
        when(service.get("course-1", "lesson-1")).thenReturn(expected);

        var result = controller.get("course-1", "lesson-1");

        assertThat(result).isSameAs(expected);
        verify(service).get("course-1", "lesson-1");
        verifyNoInteractions(audit);
        verifyNoMoreInteractions(service);
    }

    @Test
    void createsLessonAndAuditsOnlyNonSensitiveMetadata() {
        var expected = lesson("lesson-2");
        when(service.create("course-1", request)).thenReturn(expected);

        var result = controller.create("course-1", request, administrator);

        assertThat(result).isSameAs(expected);
        verify(service).create("course-1", request);
        verify(audit).record("admin-subject", "LESSON_CREATED", "LESSON", "lesson-2",
                "SUCCESS", null, "status=DRAFT");
        verifyNoMoreInteractions(service, audit);
    }

    @Test
    void updatesLessonAndAuditsItsLifecycleStatusWithoutCopyingContent() {
        var expected = lesson("lesson-1");
        when(service.update("course-1", "lesson-1", request)).thenReturn(expected);

        var result = controller.update("course-1", "lesson-1", request, administrator);

        assertThat(result).isSameAs(expected);
        verify(service).update("course-1", "lesson-1", request);
        verify(audit).record("admin-subject", "LESSON_UPDATED", "LESSON", "lesson-1",
                "SUCCESS", null, "status=DRAFT");
        verifyNoMoreInteractions(service, audit);
    }

    @Test
    void auditsStatusChangesAfterTheMutationSucceeds() {
        var published = new LessonResponse("lesson-1", "course-1", "Introduction", "introduction",
                "Summary", "Lesson body", 1, LessonStatus.PUBLISHED,
                Instant.parse("2026-01-02T00:00:00Z"), Instant.parse("2026-01-03T00:00:00Z"), 1);
        when(service.changeStatus("course-1", "lesson-1", LessonStatus.PUBLISHED)).thenReturn(published);

        assertThat(controller.status("course-1", "lesson-1", LessonStatus.PUBLISHED, administrator))
                .isSameAs(published);

        verify(service).changeStatus("course-1", "lesson-1", LessonStatus.PUBLISHED);
        verify(audit).record("admin-subject", "LESSON_STATUS_CHANGED", "LESSON", "lesson-1",
                "SUCCESS", null, "to=PUBLISHED");
        verifyNoMoreInteractions(service, audit);
    }

    @Test
    void archivesLessonAndWritesAuditEvent() {
        controller.archive("course-1", "lesson-1", administrator);

        verify(service).archive("course-1", "lesson-1");
        verify(audit).record("admin-subject", "LESSON_ARCHIVED", "LESSON", "lesson-1",
                "SUCCESS", null, "status=ARCHIVED");
        verifyNoMoreInteractions(service, audit);
    }

    @Test
    void requiresAdminRoleAndTransactionalAuditForEveryMutation() throws NoSuchMethodException {
        assertThat(AdminLessonController.class.getAnnotation(PreAuthorize.class).value())
                .isEqualTo("hasRole('ADMIN')");
        assertTransactional("create", String.class, LessonRequest.class,
                org.springframework.security.core.Authentication.class);
        assertTransactional("update", String.class, String.class, LessonRequest.class,
                org.springframework.security.core.Authentication.class);
        assertTransactional("status", String.class, String.class, LessonStatus.class,
                org.springframework.security.core.Authentication.class);
        assertTransactional("archive", String.class, String.class,
                org.springframework.security.core.Authentication.class);
    }

    private void assertTransactional(String method, Class<?>... parameters) throws NoSuchMethodException {
        assertThat(AdminLessonController.class.getMethod(method, parameters).getAnnotation(Transactional.class))
                .as(method).isNotNull();
    }

    private LessonResponse lesson(String id) {
        var now = Instant.parse("2026-01-02T00:00:00Z");
        return new LessonResponse(id, "course-1", "Introduction", "introduction",
                "Summary", "Lesson body", 1, LessonStatus.DRAFT, now, now, 0);
    }
}
