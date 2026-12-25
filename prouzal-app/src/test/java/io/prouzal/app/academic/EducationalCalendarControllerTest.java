package io.prouzal.app.academic;

import io.prouzal.catalog.application.CourseCatalogService;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class EducationalCalendarControllerTest {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final CourseCatalogService catalog = mock(CourseCatalogService.class);
    private final EducationalCalendarController controller =
            new EducationalCalendarController(jdbc, catalog, "Asia/Tehran");

    @Test
    void rejectsMissingIdentityWithoutDatabaseAccess() {
        assertEquals(401, assertThrows(ResponseStatusException.class, () -> controller.learnerCalendar(
                LocalDate.parse("2026-01-01"), LocalDate.parse("2026-01-07"), null))
                .getStatusCode().value());
        verifyNoInteractions(jdbc, catalog);
    }

    @Test
    void rejectsReversedOrExcessiveDateRanges() {
        var auth = authentication("learner-1");
        assertEquals(400, assertThrows(ResponseStatusException.class, () -> controller.learnerCalendar(
                LocalDate.parse("2026-01-08"), LocalDate.parse("2026-01-01"), auth))
                .getStatusCode().value());
        assertEquals(400, assertThrows(ResponseStatusException.class, () -> controller.learnerCalendar(
                LocalDate.parse("2026-01-01"), LocalDate.parse("2026-03-10"), auth))
                .getStatusCode().value());
        verifyNoInteractions(jdbc, catalog);
    }

    @Test
    void scopesLearnerCalendarQueriesToItsMembershipAndRequestedRange() {
        when(jdbc.query(contains("SCHOOL_CLASS_SCHEDULES"), any(RowMapper.class), any(Object[].class)))
                .thenReturn(List.of());
        when(jdbc.query(contains("SCHOOL_ONLINE_SESSIONS"), any(RowMapper.class), any(Object[].class)))
                .thenReturn(List.of());

        var result = controller.learnerCalendar(LocalDate.parse("2026-01-01"),
                LocalDate.parse("2026-01-07"), authentication("learner-1"));

        assertTrue(result.isEmpty());
        verify(jdbc).query(argThat(sql -> sql.contains("SCHOOL_CLASSROOM_MEMBERS")
                        && sql.contains("m.USER_SUBJECT=? AND m.MEMBER_ROLE=?")
                        && sql.contains("y.STARTS_ON<=? AND y.ENDS_ON>=?")),
                any(RowMapper.class), any(Object[].class));
        verify(jdbc).query(argThat(sql -> sql.contains("SCHOOL_ONLINE_SESSIONS")
                        && sql.contains("m.USER_SUBJECT=? AND m.MEMBER_ROLE=?")
                        && sql.contains("s.STARTS_AT < ? AND s.ENDS_AT >= ?")),
                any(RowMapper.class), any(Object[].class));
        verifyNoInteractions(catalog);
    }

    @Test
    void expandsWeeklySchedulesIntoOccurrencesWithinTheAcademicYear() {
        var monday = LocalDate.parse("2026-01-05");
        var schedule = new EducationalCalendarController.ScheduleRow(
                "schedule-1", "course-1", 1, 540, 600, "Room A", "Class 1", "G1", "2025-2026",
                LocalDate.parse("2025-09-01"), LocalDate.parse("2026-06-30"));
        when(jdbc.query(contains("SCHOOL_CLASS_SCHEDULES"), any(RowMapper.class), any(Object[].class)))
                .thenReturn(List.of(schedule));
        when(jdbc.query(contains("SCHOOL_ONLINE_SESSIONS"), any(RowMapper.class), any(Object[].class)))
                .thenReturn(List.of());
        when(catalog.findSummariesByIds(anyCollection(), eq(""))).thenReturn(List.of());

        var events = controller.learnerCalendar(monday, monday.plusDays(13), authentication("learner-1"));

        assertEquals(2, events.size());
        assertEquals("CLASS", events.get(0).type());
        assertEquals("2026-01-05T09:00", events.get(0).startsAt().toString());
        assertEquals("2026-01-05T10:00", events.get(0).endsAt().toString());
        assertEquals("Room A", events.get(0).roomLabel());
    }

    @Test
    void teacherCalendarAlsoRestrictsSchedulesToTheAuthenticatedTeacher() {
        when(jdbc.query(contains("SCHOOL_CLASS_SCHEDULES"), any(RowMapper.class), any(Object[].class)))
                .thenReturn(List.of());
        when(jdbc.query(contains("SCHOOL_ONLINE_SESSIONS"), any(RowMapper.class), any(Object[].class)))
                .thenReturn(List.of());

        controller.teacherCalendar(LocalDate.parse("2026-01-01"),
                LocalDate.parse("2026-01-07"), authentication("teacher-1"));

        verify(jdbc).query(argThat(sql -> sql.contains("s.TEACHER_SUBJECT=?")),
                any(RowMapper.class), any(Object[].class));
    }

    private JwtAuthenticationToken authentication(String subject) {
        Jwt jwt = Jwt.withTokenValue("test-token").header("alg", "none").subject(subject).build();
        return new JwtAuthenticationToken(jwt);
    }
}
