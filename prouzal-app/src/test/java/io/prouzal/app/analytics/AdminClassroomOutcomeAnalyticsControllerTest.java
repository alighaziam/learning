package io.prouzal.app.analytics;

import io.prouzal.assessment.api.dto.OfferingAssessmentPerformanceSummary;
import io.prouzal.assessment.application.AssessmentService;
import io.prouzal.catalog.application.CourseCatalogService;
import io.prouzal.learning.api.dto.OfferingEnrollmentAnalytics;
import io.prouzal.learning.application.LearningService;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.*;

class AdminClassroomOutcomeAnalyticsControllerTest {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final LearningService learning = mock(LearningService.class);
    private final AssessmentService assessment = mock(AssessmentService.class);
    private final CourseCatalogService courses = mock(CourseCatalogService.class);
    private final AdminClassroomOutcomeAnalyticsController controller =
            new AdminClassroomOutcomeAnalyticsController(jdbc, learning, assessment, courses);

    @Test
    void combinesOfferingScopedEnrollmentAndBestAssessmentOutcomesWithoutLearnerIdentifiers() {
        Instant from = Instant.parse("2026-12-01T00:00:00Z");
        Instant to = Instant.parse("2026-12-10T00:00:00Z");
        when(jdbc.queryForList(contains("SCHOOL_CLASSROOM_OFFERINGS"))).thenReturn(List.of(Map.of(
                "OFFERING_ID", "offering-1", "COURSE_ID", "course-1", "OFFERING_STATUS", "ACTIVE",
                "CLASSROOM_ID", "class-1", "CLASSROOM_TITLE", "هفتم الف", "GRADE_CODE", "7",
                "ACADEMIC_YEAR_TITLE", "۱۴۰۵-۱۴۰۶")));
        when(learning.offeringEnrollmentAnalytics(from, to)).thenReturn(List.of(
                new OfferingEnrollmentAnalytics("offering-1", 8, 2, 1, 5)));
        when(assessment.offeringPerformanceSummaries(from, to)).thenReturn(List.of(
                new OfferingAssessmentPerformanceSummary("offering-1", 3, 6, 12, 9,
                        new BigDecimal("78.50"), new BigDecimal("75.00"))));

        var rows = controller.classroomOutcomes(from, to);

        assertThat(rows).singleElement().satisfies(row -> {
            assertThat(row.classroomTitle()).isEqualTo("هفتم الف");
            assertThat(row.courseTitle()).isEqualTo("دوره نامشخص");
            assertThat(row.activeEnrollments()).isEqualTo(8);
            assertThat(row.completedEnrollments()).isEqualTo(2);
            assertThat(row.cancelledEnrollments()).isEqualTo(1);
            assertThat(row.completionRatePercent()).isEqualByComparingTo("20.00");
            assertThat(row.progressActivityRatePercent()).isEqualByComparingTo("50.00");
            assertThat(row.assessmentCount()).isEqualTo(3);
            assertThat(row.assessmentParticipants()).isEqualTo(6);
            assertThat(row.bestAttemptCount()).isEqualTo(12);
            assertThat(row.passedAttemptCount()).isEqualTo(9);
            assertThat(row.averageScorePercent()).isEqualByComparingTo("78.50");
            assertThat(row.passRatePercent()).isEqualByComparingTo("75.00");
        });
        verify(learning).offeringEnrollmentAnalytics(from, to);
        verify(assessment).offeringPerformanceSummaries(from, to);
    }

    @Test
    void includesOfferingsWithoutActivityAndLeavesRatesNullWhenDenominatorsAreZero() {
        Instant from = Instant.parse("2026-12-01T00:00:00Z");
        Instant to = Instant.parse("2026-12-10T00:00:00Z");
        when(jdbc.queryForList(contains("SCHOOL_CLASSROOM_OFFERINGS"))).thenReturn(List.of(Map.of(
                "OFFERING_ID", "offering-2", "COURSE_ID", "course-2", "OFFERING_STATUS", "CLOSED",
                "CLASSROOM_ID", "class-2", "CLASSROOM_TITLE", "هشتم ب", "GRADE_CODE", "8",
                "ACADEMIC_YEAR_TITLE", "۱۴۰۵-۱۴۰۶")));
        when(learning.offeringEnrollmentAnalytics(from, to)).thenReturn(List.of());
        when(assessment.offeringPerformanceSummaries(from, to)).thenReturn(List.of());

        assertThat(controller.classroomOutcomes(from, to)).singleElement().satisfies(row -> {
            assertThat(row.activeEnrollments()).isZero();
            assertThat(row.completionRatePercent()).isNull();
            assertThat(row.progressActivityRatePercent()).isNull();
            assertThat(row.passRatePercent()).isNull();
            assertThat(row.averageScorePercent()).isNull();
        });
    }

    @Test
    void rejectsInvalidRangeBeforeCallingAnyDependency() {
        Instant same = Instant.parse("2026-12-10T00:00:00Z");
        assertThatThrownBy(() -> controller.classroomOutcomes(same, same))
                .isInstanceOf(ResponseStatusException.class);
        verifyNoInteractions(jdbc, learning, assessment, courses);
    }
}
