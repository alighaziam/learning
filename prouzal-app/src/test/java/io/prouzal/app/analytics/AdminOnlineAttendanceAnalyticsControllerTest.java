package io.prouzal.app.analytics;

import io.prouzal.catalog.api.dto.CourseResponse;
import io.prouzal.catalog.application.CourseCatalogService;
import io.prouzal.catalog.domain.model.CourseStatus;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AdminOnlineAttendanceAnalyticsControllerTest {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final CourseCatalogService courses = mock(CourseCatalogService.class);
    private final AdminOnlineAttendanceAnalyticsController controller =
            new AdminOnlineAttendanceAnalyticsController(jdbc, courses);

    @Test
    void combinesAggregatedOnlineAttendanceWithCatalogCourseTitles() {
        Instant from = Instant.parse("2026-12-01T00:00:00Z");
        Instant to = Instant.parse("2026-12-10T00:00:00Z");
        var summary = new AdminOnlineAttendanceAnalyticsController.CourseOnlineAttendancePerformance(
                "course-1", 8, 7, 42, 30, new BigDecimal("1250.5"), 35, 30, 3, 1, 1);
        when(jdbc.query(anyString(),
                org.mockito.ArgumentMatchers.<RowMapper<AdminOnlineAttendanceAnalyticsController.CourseOnlineAttendancePerformance>>any(),
                any(Object[].class))).thenReturn(List.of(summary));
        when(courses.findSummariesByIds(List.of("course-1"), null)).thenReturn(List.of(
                new CourseResponse("course-1", "ریاضی", "math", null,
                        CourseStatus.PUBLISHED, from, from, 1)));

        var result = controller.onlineAttendance(from, to);

        assertThat(result).singleElement().satisfies(row -> {
            assertThat(row.courseTitle()).isEqualTo("ریاضی");
            assertThat(row.sessionCount()).isEqualTo(8);
            assertThat(row.endedSessionCount()).isEqualTo(7);
            assertThat(row.learnerParticipants()).isEqualTo(42);
            assertThat(row.qualifiedAttendance()).isEqualTo(30);
            assertThat(row.averageDurationSeconds()).isEqualByComparingTo("1250.5");
            assertThat(row.presentRecords()).isEqualTo(30);
            assertThat(row.absentRecords()).isEqualTo(3);
            assertThat(row.lateRecords()).isEqualTo(1);
            assertThat(row.excusedRecords()).isEqualTo(1);
        });
        verify(jdbc).query(anyString(), any(RowMapper.class), any(Object[].class));
        verify(courses).findSummariesByIds(List.of("course-1"), null);
    }

    @Test
    void rejectsInvalidDateRangeBeforeQueryingDatabase() {
        Instant same = Instant.parse("2026-12-10T00:00:00Z");
        assertThatThrownBy(() -> controller.onlineAttendance(same, same))
                .isInstanceOf(ResponseStatusException.class);
        verifyNoInteractions(jdbc, courses);
    }

    @Test
    void doesNotCallCatalogWhenThereAreNoOnlineSessions() {
        Instant from = Instant.parse("2026-12-01T00:00:00Z");
        Instant to = Instant.parse("2026-12-02T00:00:00Z");
        when(jdbc.query(anyString(),
                org.mockito.ArgumentMatchers.<RowMapper<AdminOnlineAttendanceAnalyticsController.CourseOnlineAttendancePerformance>>any(),
                any(Object[].class))).thenReturn(List.of());

        assertThat(controller.onlineAttendance(from, to)).isEmpty();
        verifyNoInteractions(courses);
    }
}
