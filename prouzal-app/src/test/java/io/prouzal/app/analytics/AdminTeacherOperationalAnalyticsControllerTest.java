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

class AdminTeacherOperationalAnalyticsControllerTest {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final AdminTeacherOperationalAnalyticsController controller =
            new AdminTeacherOperationalAnalyticsController(jdbc);

    @Test
    void combinesCurrentScheduleSnapshotWithTeacherPresenceInSelectedPeriod() {
        Instant from = Instant.parse("2026-12-01T00:00:00Z");
        Instant to = Instant.parse("2026-12-10T00:00:00Z");
        when(jdbc.queryForList(contains("DISTINCT USER_SUBJECT"), eq(String.class)))
                .thenReturn(List.of("teacher-1", "teacher-2"));
        when(jdbc.queryForList(contains("WEEKLY_SLOT_COUNT")))
                .thenReturn(List.of(Map.of("TEACHER_SUBJECT", "teacher-1",
                        "WEEKLY_SLOT_COUNT", 4L, "WEEKLY_MINUTES", 180L)));
        when(jdbc.queryForList(contains("ONLINE_SESSIONS_ATTENDED"), any(Object[].class)))
                .thenReturn(List.of(Map.of("TEACHER_SUBJECT", "teacher-1",
                        "ONLINE_SESSIONS_ATTENDED", 2L, "ONLINE_CONNECTED_SECONDS", 7200L)));

        var rows = controller.teacherOperations(from, to);

        assertThat(rows).hasSize(2);
        assertThat(rows.get(0).teacherSubject()).isEqualTo("teacher-1");
        assertThat(rows.get(0).weeklyScheduledSlots()).isEqualTo(4);
        assertThat(rows.get(0).weeklyScheduledMinutes()).isEqualTo(180);
        assertThat(rows.get(0).onlineSessionsAttended()).isEqualTo(2);
        assertThat(rows.get(0).onlineConnectedMinutes()).isEqualByComparingTo("120.00");
        assertThat(rows.get(1).teacherSubject()).isEqualTo("teacher-2");
        assertThat(rows.get(1).weeklyScheduledSlots()).isZero();
        assertThat(rows.get(1).onlineSessionsAttended()).isZero();
        assertThat(rows.get(1).onlineConnectedMinutes()).isEqualByComparingTo(BigDecimal.ZERO);
        verify(jdbc).queryForList(contains("ONLINE_SESSIONS_ATTENDED"),
                eq(new Object[]{Timestamp.from(from), Timestamp.from(to)}));
    }

    @Test
    void rejectsInvalidRangeBeforeQueryingDatabase() {
        Instant same = Instant.parse("2026-12-10T00:00:00Z");
        assertThatThrownBy(() -> controller.teacherOperations(same, same))
                .isInstanceOf(ResponseStatusException.class);
        verifyNoInteractions(jdbc);
    }
}
