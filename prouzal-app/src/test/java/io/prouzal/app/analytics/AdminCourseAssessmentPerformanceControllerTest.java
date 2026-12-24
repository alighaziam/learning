package io.prouzal.app.analytics;

import io.prouzal.assessment.api.dto.CourseAssessmentPerformanceSummary;
import io.prouzal.assessment.application.AssessmentService;
import io.prouzal.catalog.api.dto.CourseResponse;
import io.prouzal.catalog.application.CourseCatalogService;
import io.prouzal.catalog.domain.model.CourseStatus;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AdminCourseAssessmentPerformanceControllerTest {
    private final AssessmentService assessments = mock(AssessmentService.class);
    private final CourseCatalogService courses = mock(CourseCatalogService.class);
    private final AdminCourseAssessmentPerformanceController controller =
            new AdminCourseAssessmentPerformanceController(assessments, courses);

    @Test
    void combinesAssessmentOwnedAggregatesWithCatalogOwnedCourseTitles() {
        Instant from = Instant.parse("2026-12-01T00:00:00Z");
        Instant to = Instant.parse("2026-12-10T00:00:00Z");
        when(assessments.coursePerformanceSummaries(from, to)).thenReturn(List.of(
                new CourseAssessmentPerformanceSummary("course-1", 4, 25, 18,
                        new BigDecimal("76.40"), new BigDecimal("72.00"))));
        when(courses.findSummariesByIds(List.of("course-1"), null)).thenReturn(List.of(
                new CourseResponse("course-1", "Java پیشرفته", "java-advanced", null,
                        CourseStatus.PUBLISHED, from, from, 1)));

        var result = controller.performance(from, to);

        assertThat(result).hasSize(1);
        assertThat(result.getFirst().courseTitle()).isEqualTo("Java پیشرفته");
        assertThat(result.getFirst().bestAttemptCount()).isEqualTo(25);
        assertThat(result.getFirst().averageScorePercent()).isEqualByComparingTo("76.40");
        assertThat(result.getFirst().passRatePercent()).isEqualByComparingTo("72.00");
        verify(assessments).coursePerformanceSummaries(from, to);
        verify(courses).findSummariesByIds(List.of("course-1"), null);
    }

    @Test
    void rejectsInvalidDateRangeBeforeCallingModuleServices() {
        Instant from = Instant.parse("2026-12-10T00:00:00Z");
        assertThatThrownBy(() -> controller.performance(from, from))
                .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        verifyNoInteractions(assessments, courses);
    }

    @Test
    void returnsEmptyWhenNoSubmittedAttemptsExist() {
        Instant from = Instant.parse("2026-12-01T00:00:00Z");
        Instant to = Instant.parse("2026-12-02T00:00:00Z");
        when(assessments.coursePerformanceSummaries(from, to)).thenReturn(List.of());

        assertThat(controller.performance(from, to)).isEmpty();
        verifyNoInteractions(courses);
    }
}
