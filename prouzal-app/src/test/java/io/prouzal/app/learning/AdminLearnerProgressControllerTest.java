package io.prouzal.app.learning;

import io.prouzal.catalog.api.dto.CourseResponse;
import io.prouzal.catalog.application.CourseCatalogService;
import io.prouzal.catalog.domain.model.CourseStatus;
import io.prouzal.learning.application.AdminLearnerProgressQueryService;
import io.prouzal.users.api.dto.UserProfileResponse;
import io.prouzal.users.application.AdminUserService;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AdminLearnerProgressControllerTest {
    private final AdminUserService users = mock(AdminUserService.class);
    private final AdminLearnerProgressQueryService progress = mock(AdminLearnerProgressQueryService.class);
    private final CourseCatalogService courses = mock(CourseCatalogService.class);
    private final AdminLearnerProgressController controller =
            new AdminLearnerProgressController(users, progress, courses);

    @Test
    void composesPublicModuleQueriesForTheSelectedLearner() {
        Instant now = Instant.parse("2026-12-25T10:00:00Z");
        when(users.get("user-1")).thenReturn(new UserProfileResponse(
                "user-1", "subject-1", "learner@example.invalid", "Learner", "ACTIVE", now, now));
        var row = new AdminLearnerProgressQueryService.LearnerCourseProgress(
                "course-1", "ACTIVE", 3, now);
        when(progress.findByLearnerSubject("subject-1", 0, 5))
                .thenReturn(new PageImpl<>(List.of(row)));
        when(courses.findSummariesByIds(List.of("course-1"), ""))
                .thenReturn(List.of(new CourseResponse("course-1", "Math", "math", null,
                        CourseStatus.PUBLISHED, now, now, 0)));

        var result = controller.learning("user-1", 0, 5, administrator());

        assertEquals(1, result.getTotalElements());
        assertEquals("course-1", result.getContent().getFirst().courseId());
        assertEquals("Math", result.getContent().getFirst().title());
        assertEquals(3, result.getContent().getFirst().completedLessons());
        verify(progress).findByLearnerSubject("subject-1", 0, 5);
        verify(courses).findSummariesByIds(List.of("course-1"), "");
    }

    @Test
    void auditsSuccessfulAdministrativeLearnerProgressRead() {
        var recorder = mock(LearnerProgressReadAuditRecorder.class);
        var audited = new AdminLearnerProgressController(users, progress, courses, recorder);
        Instant now = Instant.parse("2026-12-25T10:00:00Z");
        when(users.get("user-1")).thenReturn(new UserProfileResponse(
                "user-1", "subject-1", "learner@example.invalid", "Learner", "ACTIVE", now, now));
        when(progress.findByLearnerSubject("subject-1", 0, 5)).thenReturn(new PageImpl<>(List.of()));
        when(courses.findSummariesByIds(List.of(), "")).thenReturn(List.of());

        audited.learning("user-1", 0, 5, administrator());

        verify(recorder).record("admin-subject", "ADMIN_LEARNER_PROGRESS_VIEWED",
                "LEARNER_PROGRESS", "user-1", "page=0;size=5;total=0");
    }

    @Test
    void propagatesNotFoundForUnknownUsersWithoutQueryingOtherModules() {
        when(users.get("unknown")).thenThrow(new ResponseStatusException(
                org.springframework.http.HttpStatus.NOT_FOUND, "User not found"));

        assertThrows(ResponseStatusException.class, () -> controller.learning("unknown", 0, 5, administrator()));
        verifyNoInteractions(progress, courses);
    }
    private UsernamePasswordAuthenticationToken administrator() {
        return new UsernamePasswordAuthenticationToken("admin-subject", "n/a");
    }

}
