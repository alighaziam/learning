package io.prouzal.app.academic;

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
    private final LearnerAttendanceController controller = new LearnerAttendanceController(jdbc);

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
                && sql.contains("SCHOOL_ATTENDANCE_SESSIONS")), any(RowMapper.class), any(Object[].class));
    }

    @Test
    void rejectsMissingIdentityWithoutDatabaseAccess() {
        assertEquals(401, assertThrows(ResponseStatusException.class,
                () -> controller.getAttendance(null, null, null, 0, 20, null)).getStatusCode().value());
        verifyNoInteractions(jdbc);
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
        verifyNoInteractions(jdbc);
    }

    @Test
    void treatsLikeWildcardsAsLiteralSearchCharacters() {
        when(jdbc.queryForObject(anyString(), eq(Long.class), any(Object[].class))).thenReturn(0L);
        when(jdbc.queryForMap(anyString(), any(Object[].class))).thenReturn(Map.of(
                "TOTAL", 0L, "PRESENT_COUNT", 0L, "ABSENT_COUNT", 0L,
                "LATE_COUNT", 0L, "EXCUSED_COUNT", 0L));
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenReturn(List.of());

        controller.getAttendance("%_", null, null, 0, 20, authentication("learner-123"));

        verify(jdbc).queryForObject(contains("ESCAPE '\\'"), eq(Long.class),
                eq("learner-123"), eq("%\\%\\_%"));
        verify(jdbc).queryForMap(contains("ESCAPE '\\'"), eq("learner-123"), eq("%\\%\\_%"));
    }

    private JwtAuthenticationToken authentication(String subject) {
        Jwt jwt = Jwt.withTokenValue("test-token").header("alg", "none").subject(subject).build();
        return new JwtAuthenticationToken(jwt);
    }
}
