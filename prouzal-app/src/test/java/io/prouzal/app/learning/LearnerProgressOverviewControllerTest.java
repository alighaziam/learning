package io.prouzal.app.learning;

import io.prouzal.catalog.application.CourseCatalogService;
import io.prouzal.learning.application.port.PublishedLessonLookup;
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

class LearnerProgressOverviewControllerTest {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final CourseCatalogService catalog = mock(CourseCatalogService.class);
    private final PublishedLessonLookup publishedLessons = mock(PublishedLessonLookup.class);
    private final LearnerProgressOverviewController controller =
            new LearnerProgressOverviewController(jdbc, catalog, publishedLessons);

    @Test
    void scopesCountQueryToAuthenticatedLearnerAndReturnsEmptyPage() {
        when(jdbc.queryForObject(anyString(), eq(Long.class), any(Object[].class))).thenReturn(0L);

        var result = controller.getProgress(null, 0, 10, authentication("learner-123"));

        assertEquals(0, result.totalElements());
        assertEquals(0, result.totalPages());
        assertTrue(result.items().isEmpty());
        verify(jdbc).queryForObject(argThat(sql -> sql.contains("FROM LEARNING_ENROLLMENTS")
                && sql.contains("LEARNER_SUBJECT=?")
                && sql.contains("STATUS<>'CANCELLED'")
                && !sql.contains("CONTENT_LESSONS")
                && !sql.contains("CATALOG_COURSES")), eq(Long.class), eq("learner-123"));
        verifyNoInteractions(catalog, publishedLessons);
    }

    @Test
    void appliesDatabaseOffsetPaginationAndStableOrdering() {
        when(jdbc.queryForObject(anyString(), eq(Long.class), any(Object[].class))).thenReturn(27L);
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenReturn(List.of());

        var result = controller.getProgress(null, 2, 10, authentication("learner-123"));

        assertEquals(27, result.totalElements());
        assertEquals(3, result.totalPages());
        assertEquals(2, result.page());
        verify(jdbc).query(argThat(sql -> sql.contains("ORDER BY UPDATED_AT DESC, COURSE_ID ASC, ID ASC")
                        && sql.contains("OFFSET ? ROWS FETCH NEXT ? ROWS ONLY")
                        && sql.contains("LEARNER_SUBJECT=?")),
                any(RowMapper.class), eq("learner-123"), eq(20L), eq(10));
    }

    @Test
    void delegatesCourseTitleSearchToCatalogAndDoesNotQueryOtherContexts() {
        when(jdbc.queryForList(contains("SELECT COURSE_ID"), eq(String.class), eq("learner-123")))
                .thenReturn(List.of("course-1", "course-2"));
        when(catalog.findSummariesByIds(anyCollection(), eq("java"))).thenReturn(List.of());

        var result = controller.getProgress(" java ", 0, 10, authentication("learner-123"));

        assertTrue(result.items().isEmpty());
        assertEquals(0, result.totalElements());
        verify(catalog).findSummariesByIds(List.of("course-1", "course-2"), "java");
        verify(jdbc, never()).queryForObject(anyString(), eq(Long.class), any(Object[].class));
        verifyNoInteractions(publishedLessons);
    }

    @Test
    void rejectsMissingIdentityWithoutDatabaseAccess() {
        assertEquals(401, assertThrows(ResponseStatusException.class,
                () -> controller.getProgress(null, 0, 10, null)).getStatusCode().value());
        verifyNoInteractions(jdbc, catalog, publishedLessons);
    }

    @Test
    void rejectsInvalidPagingAndOverlongSearch() {
        assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> controller.getProgress(null, -1, 10, authentication("learner-123"))).getStatusCode().value());
        assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> controller.getProgress("x".repeat(101), 0, 10, authentication("learner-123"))).getStatusCode().value());
        verifyNoInteractions(jdbc, catalog, publishedLessons);
    }

    private JwtAuthenticationToken authentication(String subject) {
        Jwt jwt = Jwt.withTokenValue("test-token").header("alg", "none").subject(subject).build();
        return new JwtAuthenticationToken(jwt);
    }
}
