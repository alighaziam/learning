package io.prouzal.app.academic;

import io.prouzal.catalog.application.CourseCatalogService;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class LearnerAttendanceControllerTest {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final CourseCatalogService catalog = mock(CourseCatalogService.class);
    private final LearnerAttendanceController controller = new LearnerAttendanceController(jdbc, catalog);

    @Test
    void returnsOnlyAuthenticatedLearnersAttendanceAndSummary() {
        when(jdbc.queryForObject(anyString(), eq(Long.class), any(Object[].class))).thenReturn(0L);
        when(jdbc.queryForMap(anyString(), any(Object[].class))).thenReturn(Map.of(
                "TOTAL", 0L, "PRESENT_COUNT", 0L, "ABSENT_COUNT", 0L,
                "LATE_COUNT", 0L, "EXCUSED_COUNT", 0L));
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenReturn(List.of());

        var result = controller.getAttendance(null, null, null, 0, 20, authentication("learner-123"));

        assertEquals(0, result.totalElements());
        assertEquals(0, result.summary().total());
        assertTrue(result.items().isEmpty());
        verify(jdbc).queryForObject(contains("r.LEARNER_SUBJECT=?"), eq(Long.class), eq("learner-123"));
        verify(jdbc).queryForMap(contains("r.LEARNER_SUBJECT=?"), eq("learner-123"));
        verify(jdbc).query(argThat(sql -> sql.contains("r.LEARNER_SUBJECT=?")
                && sql.contains("SCHOOL_ATTENDANCE_SESSIONS")
                && !sql.contains("CATALOG_COURSES")), any(RowMapper.class), any(Object[].class));
        verifyNoInteractions(catalog);
    }

    @Test
    void auditsLearnerAttendanceReadsWithoutPersistingPerRecordDetails() {
        LearnerAttendanceReadAuditRecorder readAudit = mock(LearnerAttendanceReadAuditRecorder.class);
        LearnerAttendanceController audited = new LearnerAttendanceController(jdbc, catalog, readAudit);
        when(jdbc.queryForObject(anyString(), eq(Long.class), any(Object[].class))).thenReturn(0L);
        when(jdbc.queryForMap(anyString(), any(Object[].class))).thenReturn(Map.of(
                "TOTAL", 0L, "PRESENT_COUNT", 0L, "ABSENT_COUNT", 0L,
                "LATE_COUNT", 0L, "EXCUSED_COUNT", 0L));
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenReturn(List.of());

        var result = audited.getAttendance(null, null, null, 1, 10, authentication("learner-123"));

        assertEquals(0, result.totalElements());
        verify(readAudit).recordRead("learner-123", 1, 10, 0);
    }

    @Test
    void delegatesCourseTitleSearchToCatalogWithoutCrossContextSql() {
        when(jdbc.queryForList(contains("SELECT DISTINCT s.COURSE_ID"), eq(String.class), any(Object[].class)))
                .thenReturn(List.of("course-1"));
        when(catalog.findSummariesByIds(List.of("course-1"), "%_")).thenReturn(List.of());

        var result = controller.getAttendance("%_", null, null, 0, 20, authentication("learner-123"));

        assertEquals(0, result.totalElements());
        assertTrue(result.items().isEmpty());
        verify(jdbc).queryForList(argThat(sql -> sql.contains("r.LEARNER_SUBJECT=?")
                && !sql.contains("CATALOG_COURSES")), eq(String.class), eq("learner-123"));
        verify(catalog).findSummariesByIds(List.of("course-1"), "%_");
        verify(jdbc, never()).queryForObject(anyString(), eq(Long.class), any(Object[].class));
    }

    @Test
    void rejectsMissingIdentityWithoutDatabaseAccess() {
        assertEquals(401, assertThrows(ResponseStatusException.class,
                () -> controller.getAttendance(null, null, null, 0, 20, null)).getStatusCode().value());
        verifyNoInteractions(jdbc, catalog);
    }

    @Test
    void rejectsInvalidPagingDateRangeAndSearchLength() {
        var auth = authentication("learner-123");
        assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> controller.getAttendance(null, null, null, -1, 20, auth)).getStatusCode().value());
        assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> controller.getAttendance(null, java.time.LocalDate.parse("2026-12-20"),
                        java.time.LocalDate.parse("2026-12-19"), 0, 20, auth)).getStatusCode().value());
        assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> controller.getAttendance("x".repeat(101), null, null, 0, 20, auth)).getStatusCode().value());
        verifyNoInteractions(jdbc, catalog);
    }

    private JwtAuthenticationToken authentication(String subject) {
        Jwt jwt = Jwt.withTokenValue("test-token").header("alg", "none").subject(subject).build();
        return new JwtAuthenticationToken(jwt);
    }
}