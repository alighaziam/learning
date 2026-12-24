package io.prouzal.app.analytics;

import io.prouzal.catalog.api.dto.CourseResponse;
import io.prouzal.catalog.application.CourseCatalogService;
import io.prouzal.catalog.domain.model.CourseStatus;
import io.prouzal.learning.api.dto.CourseEnrollmentAnalytics;
import io.prouzal.learning.application.LearningService;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class AdminCourseEnrollmentAnalyticsControllerTest {
    private final LearningService learning = mock(LearningService.class);
    private final CourseCatalogService courses = mock(CourseCatalogService.class);
    private final AdminCourseEnrollmentAnalyticsController controller =
            new AdminCourseEnrollmentAnalyticsController(learning, courses);

    @Test
    void combinesLearningOwnedAggregatesWithCatalogTitles() {
        Instant from = Instant.parse("2026-12-01T00:00:00Z");
        Instant to = Instant.parse("2026-12-10T00:00:00Z");
        when(learning.courseEnrollmentAnalytics(from, to)).thenReturn(List.of(
                new CourseEnrollmentAnalytics("course-1", 50, 30, 12, 8, 10, 22)));
        when(courses.findSummariesByIds(List.of("course-1"), null)).thenReturn(List.of(
                new CourseResponse("course-1", "ریاضی", "math", null,
                        CourseStatus.PUBLISHED, from, from, 1)));

        var result = controller.courseEnrollments(from, to);

        assertThat(result).singleElement().satisfies(row -> {
            assertThat(row.courseTitle()).isEqualTo("ریاضی");
            assertThat(row.totalEnrollments()).isEqualTo(50);
            assertThat(row.activeEnrollments()).isEqualTo(30);
            assertThat(row.completedEnrollments()).isEqualTo(12);
            assertThat(row.cancelledEnrollments()).isEqualTo(8);
            assertThat(row.newEnrollmentsInPeriod()).isEqualTo(10);
            assertThat(row.enrollmentsWithProgressInPeriod()).isEqualTo(22);
            assertThat(row.completionRatePercent()).isEqualByComparingTo("28.57");
            assertThat(row.progressActivityRatePercent()).isEqualByComparingTo("52.38");
        });
        verify(learning).courseEnrollmentAnalytics(from, to);
        verify(courses).findSummariesByIds(List.of("course-1"), null);
    }


    @Test
    void returnsNullRatesWhenCourseHasNoActiveOrCompletedEnrollments() {
        Instant from = Instant.parse("2026-12-01T00:00:00Z");
        Instant to = Instant.parse("2026-12-10T00:00:00Z");
        when(learning.courseEnrollmentAnalytics(from, to)).thenReturn(List.of(
                new CourseEnrollmentAnalytics("course-2", 4, 0, 0, 4, 0, 0)));
        when(courses.findSummariesByIds(List.of("course-2"), null)).thenReturn(List.of());

        var result = controller.courseEnrollments(from, to);

        assertThat(result).singleElement().satisfies(row -> {
            assertThat(row.completionRatePercent()).isNull();
            assertThat(row.progressActivityRatePercent()).isNull();
        });
    }

    @Test
    void rejectsInvalidDateRangeBeforeCallingModuleServices() {
        Instant same = Instant.parse("2026-12-10T00:00:00Z");
        assertThatThrownBy(() -> controller.courseEnrollments(same, same))
                .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        verifyNoInteractions(learning, courses);
    }

    @Test
    void returnsEmptyWhenThereAreNoEnrollments() {
        Instant from = Instant.parse("2026-12-01T00:00:00Z");
        Instant to = Instant.parse("2026-12-02T00:00:00Z");
        when(learning.courseEnrollmentAnalytics(from, to)).thenReturn(List.of());

        assertThat(controller.courseEnrollments(from, to)).isEmpty();
        verifyNoInteractions(courses);
    }
}
