package io.prouzal.app.learning;

import io.prouzal.catalog.application.CourseCatalogService;
import io.prouzal.assessment.application.AssessmentService;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class LearnerGradebookControllerTest {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final CourseCatalogService catalog = mock(CourseCatalogService.class);
    private final AssessmentService assessmentService = mock(AssessmentService.class);
    private final LearnerGradebookController controller = new LearnerGradebookController(jdbc, catalog, assessmentService);

    @Test
    void returnsAnEmptyPageForTheAuthenticatedLearnerOnly() {
        when(jdbc.queryForObject(anyString(), eq(Long.class), any(Object[].class))).thenReturn(0L);

        var result = controller.getGradebook(null, 0, 10, authentication("learner-123"));

        assertEquals(0, result.totalElements());
        assertEquals(0, result.totalPages());
        assertTrue(result.items().isEmpty());
        verify(jdbc).queryForObject(argThat(sql -> sql.contains("LEARNER_SUBJECT=?")
                && sql.contains("STATUS<>'CANCELLED'") && !sql.contains("CATALOG_COURSES")),
                eq(Long.class), eq("learner-123"));
        verifyNoInteractions(catalog);
        verify(assessmentService).learnerGradeSummaries("learner-123");
    }

    @Test
    void delegatesCourseTitleSearchToCatalogAndKeepsLearningSqlOwned() {
        when(jdbc.queryForList(contains("SELECT COURSE_ID FROM LEARNING_ENROLLMENTS"),
                eq(String.class), any(Object[].class))).thenReturn(List.of("course-1"));
        when(catalog.findSummariesByIds(List.of("course-1"), "%_")).thenReturn(List.of());

        var result = controller.getGradebook("%_", 0, 10, authentication("learner-123"));

        assertEquals(0, result.totalElements());
        assertTrue(result.items().isEmpty());
        verify(jdbc).queryForList(argThat(sql -> sql.contains("LEARNER_SUBJECT=?")
                && !sql.contains("CATALOG_COURSES")), eq(String.class), eq("learner-123"));
        verify(catalog).findSummariesByIds(List.of("course-1"), "%_");
        verify(assessmentService).learnerGradeSummaries("learner-123");
        verify(jdbc, never()).queryForObject(anyString(), eq(Long.class), any(Object[].class));
    }

    @Test
    void rejectsMissingJwtIdentityWithoutQueryingDependencies() {
        assertEquals(401, assertThrows(ResponseStatusException.class,
                () -> controller.getGradebook(null, 0, 10, null)).getStatusCode().value());
        verifyNoInteractions(jdbc, catalog, assessmentService);
    }

    @Test
    void rejectsInvalidPagingAndOverlongSearch() {
        assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> controller.getGradebook(null, -1, 10, authentication("learner-123"))).getStatusCode().value());
        assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> controller.getGradebook("x".repeat(101), 0, 10, authentication("learner-123"))).getStatusCode().value());
        verifyNoInteractions(jdbc, catalog);
    }

    @Test
    void auditsEmptyGradebookReadsWithoutPersistingGradesOrCourseDetails() {
        LearnerGradebookAuditRecorder readAudit = mock(LearnerGradebookAuditRecorder.class);
        LearnerGradebookController audited = new LearnerGradebookController(
                jdbc, catalog, assessmentService, readAudit);
        when(jdbc.queryForObject(anyString(), eq(Long.class), any(Object[].class))).thenReturn(0L);

        var result = audited.getGradebook(null, 3, 10, authentication("learner-123"));

        assertEquals(0, result.totalElements());
        verify(readAudit).recordRead("learner-123", 3, 10, 0);
    }

    private JwtAuthenticationToken authentication(String subject) {
        Jwt jwt = Jwt.withTokenValue("test-token").header("alg", "none").subject(subject).build();
        return new JwtAuthenticationToken(jwt);
    }
}