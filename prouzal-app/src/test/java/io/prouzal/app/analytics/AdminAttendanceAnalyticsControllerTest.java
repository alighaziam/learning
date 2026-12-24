package io.prouzal.app.analytics;

import io.prouzal.catalog.api.dto.CourseResponse;
import io.prouzal.catalog.application.CourseCatalogService;
import io.prouzal.catalog.domain.model.CourseStatus;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AdminAttendanceAnalyticsControllerTest {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final CourseCatalogService courses = mock(CourseCatalogService.class);
    private final AdminAttendanceAnalyticsController controller =
            new AdminAttendanceAnalyticsController(jdbc, courses);

    @Test
    void combinesManualAndCompletedOnlineAttendanceAggregatesWithoutLearnerIdentifiers() {
        Instant from = Instant.parse("2026-12-01T00:00:00Z");
        Instant to = Instant.parse("2026-12-10T00:00:00Z");
        when(jdbc.queryForList(contains("SCHOOL_ATTENDANCE_SESSIONS"), any(Object[].class)))
                .thenReturn(List.of(Map.of(
                        "COURSE_ID", "course-1", "SESSION_COUNT", 3L, "MARKED_COUNT", 24L,
                        "PRESENT_COUNT", 18L, "ABSENT_COUNT", 3L, "LATE_COUNT", 2L, "EXCUSED_COUNT", 1L)));
        when(jdbc.queryForList(contains("SCHOOL_ONLINE_SESSIONS"), any(Object[].class)))
                .thenReturn(List.of(Map.of(
                        "COURSE_ID", "course-1", "SESSION_COUNT", 2L, "PARTICIPANT_COUNT", 16L,
                        "THRESHOLD_COUNT", 12L, "AVG_PARTICIPATION_PERCENT", new BigDecimal("68.25"))));
        when(courses.findSummariesByIds(List.of("course-1"), null)).thenReturn(List.of(
                new CourseResponse("course-1", "ریاضی", "math", null,
                        CourseStatus.PUBLISHED, from, from, 1)));

        var result = controller.attendancePerformance(from, to);

        assertThat(result).singleElement().satisfies(row -> {
            assertThat(row.courseTitle()).isEqualTo("ریاضی");
            assertThat(row.manualAttendanceSessions()).isEqualTo(3);
            assertThat(row.manualMarkedRecords()).isEqualTo(24);
            assertThat(row.presentRecords()).isEqualTo(18);
            assertThat(row.absentRecords()).isEqualTo(3);
            assertThat(row.lateRecords()).isEqualTo(2);
            assertThat(row.excusedRecords()).isEqualTo(1);
            assertThat(row.completedOnlineSessions()).isEqualTo(2);
            assertThat(row.onlineLearnerParticipants()).isEqualTo(16);
            assertThat(row.participantsMeetingHalfDuration()).isEqualTo(12);
            assertThat(row.halfDurationRatePercent()).isEqualByComparingTo("75.00");
            assertThat(row.averageOnlineParticipationPercent()).isEqualByComparingTo("68.25");
        });
        verify(jdbc).queryForList(contains("SCHOOL_ATTENDANCE_SESSIONS"), any(Object[].class));
        verify(jdbc).queryForList(contains("SCHOOL_ONLINE_SESSIONS"), any(Object[].class));
        verify(courses).findSummariesByIds(List.of("course-1"), null);
    }

    @Test
    void returnsEmptyWithoutCatalogLookupWhenNoAttendanceExists() {
        Instant from = Instant.parse("2026-12-01T00:00:00Z");
        Instant to = Instant.parse("2026-12-02T00:00:00Z");
        when(jdbc.queryForList(contains("SCHOOL_ATTENDANCE_SESSIONS"), any(Object[].class))).thenReturn(List.of());
        when(jdbc.queryForList(contains("SCHOOL_ONLINE_SESSIONS"), any(Object[].class))).thenReturn(List.of());

        assertThat(controller.attendancePerformance(from, to)).isEmpty();
        verifyNoInteractions(courses);
    }

    @Test
    void rejectsInvalidDateRangeBeforeDatabaseAccess() {
        Instant same = Instant.parse("2026-12-10T00:00:00Z");

        assertThatThrownBy(() -> controller.attendancePerformance(same, same))
                .isInstanceOf(ResponseStatusException.class);
        verifyNoInteractions(jdbc, courses);
    }
}
