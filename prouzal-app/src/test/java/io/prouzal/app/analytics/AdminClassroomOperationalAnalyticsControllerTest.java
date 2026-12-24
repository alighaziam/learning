package io.prouzal.app.analytics;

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

class AdminClassroomOperationalAnalyticsControllerTest {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final AdminClassroomOperationalAnalyticsController controller =
            new AdminClassroomOperationalAnalyticsController(jdbc);

    @Test
    void combinesClassroomMetadataWithManualAttendanceAndOnlineParticipation() {
        Instant from = Instant.parse("2026-12-01T00:00:00Z");
        Instant to = Instant.parse("2026-12-10T00:00:00Z");
        when(jdbc.queryForList(contains("SCHOOL_CLASSROOMS"))).thenReturn(List.of(Map.of(
                "CLASSROOM_ID", "class-1", "CLASSROOM_TITLE", "هفتم الف",
                "ACADEMIC_YEAR_TITLE", "۱۴۰۵-۱۴۰۶", "GRADE_CODE", "7")));
        when(jdbc.queryForList(contains("SCHOOL_ATTENDANCE_SESSIONS"), any(Object[].class)))
                .thenReturn(List.of(Map.of("CLASSROOM_ID", "class-1", "SESSION_COUNT", 3L,
                        "MARKED_COUNT", 24L, "PRESENT_COUNT", 18L, "ABSENT_COUNT", 3L,
                        "LATE_COUNT", 2L, "EXCUSED_COUNT", 1L)));
        when(jdbc.queryForList(contains("SCHOOL_ONLINE_SESSIONS"), any(Object[].class)))
                .thenReturn(List.of(Map.of("CLASSROOM_ID", "class-1", "SESSION_COUNT", 2L,
                        "PARTICIPANT_COUNT", 16L, "HALF_DURATION_COUNT", 12L,
                        "AVG_PARTICIPATION_PERCENT", new BigDecimal("68.25"))));

        var rows = controller.classroomOperations(from, to);

        assertThat(rows).singleElement().satisfies(row -> {
            assertThat(row.classroomTitle()).isEqualTo("هفتم الف");
            assertThat(row.academicYearTitle()).isEqualTo("۱۴۰۵-۱۴۰۶");
            assertThat(row.manualAttendanceSessions()).isEqualTo(3);
            assertThat(row.manualMarkedRecords()).isEqualTo(24);
            assertThat(row.presentRecords()).isEqualTo(18);
            assertThat(row.completedOnlineSessions()).isEqualTo(2);
            assertThat(row.onlineLearnerParticipants()).isEqualTo(16);
            assertThat(row.participantsMeetingHalfDuration()).isEqualTo(12);
            assertThat(row.halfDurationRatePercent()).isEqualByComparingTo("75.00");
            assertThat(row.averageOnlineParticipationPercent()).isEqualByComparingTo("68.25");
        });
    }

    @Test
    void includesClassroomsWithoutActivityAndReturnsNullRateWithoutParticipants() {
        Instant from = Instant.parse("2026-12-01T00:00:00Z");
        Instant to = Instant.parse("2026-12-10T00:00:00Z");
        when(jdbc.queryForList(contains("SCHOOL_CLASSROOMS"))).thenReturn(List.of(Map.of(
                "CLASSROOM_ID", "class-2", "CLASSROOM_TITLE", "هفتم ب",
                "ACADEMIC_YEAR_TITLE", "۱۴۰۵-۱۴۰۶", "GRADE_CODE", "7")));
        when(jdbc.queryForList(contains("SCHOOL_ATTENDANCE_SESSIONS"), any(Object[].class))).thenReturn(List.of());
        when(jdbc.queryForList(contains("SCHOOL_ONLINE_SESSIONS"), any(Object[].class))).thenReturn(List.of());

        assertThat(controller.classroomOperations(from, to)).singleElement().satisfies(row -> {
            assertThat(row.manualAttendanceSessions()).isZero();
            assertThat(row.completedOnlineSessions()).isZero();
            assertThat(row.halfDurationRatePercent()).isNull();
        });
    }

    @Test
    void rejectsInvalidRangeBeforeQueryingDatabase() {
        Instant same = Instant.parse("2026-12-10T00:00:00Z");
        assertThatThrownBy(() -> controller.classroomOperations(same, same))
                .isInstanceOf(ResponseStatusException.class);
        verifyNoInteractions(jdbc);
    }
}
