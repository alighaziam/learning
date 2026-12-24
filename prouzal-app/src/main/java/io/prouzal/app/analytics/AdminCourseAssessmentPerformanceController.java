package io.prouzal.app.analytics;

import io.prouzal.assessment.api.dto.CourseAssessmentPerformanceSummary;
import io.prouzal.assessment.application.AssessmentService;
import io.prouzal.catalog.application.CourseCatalogService;
import jakarta.validation.constraints.NotNull;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@RestController
@Validated
@PreAuthorize("hasRole('ADMIN')")
@RequestMapping("/api/v1/admin/analytics")
public class AdminCourseAssessmentPerformanceController {
    private static final Duration MAX_RANGE = Duration.ofDays(366);
    private final AssessmentService assessments;
    private final CourseCatalogService courses;

    public AdminCourseAssessmentPerformanceController(AssessmentService assessments,
                                                       CourseCatalogService courses) {
        this.assessments = assessments;
        this.courses = courses;
    }

    @GetMapping("/assessment-performance")
    public List<CoursePerformance> performance(
            @RequestParam @NotNull @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam @NotNull @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
        Instant now = Instant.now();
        if (from == null || to == null || !from.isBefore(to) || to.isAfter(now.plusSeconds(60))
                || Duration.between(from, to).compareTo(MAX_RANGE) > 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Date range must be valid, not in the future, and no longer than 366 days");
        }

        List<CourseAssessmentPerformanceSummary> summaries =
                assessments.coursePerformanceSummaries(from, to);
        if (summaries.isEmpty()) {
            return List.of();
        }
        List<String> courseIds = summaries.stream().map(CourseAssessmentPerformanceSummary::courseId).distinct().toList();
        Map<String, String> titles = courses.findSummariesByIds(courseIds, null).stream()
                .collect(Collectors.toMap(course -> course.id(), course -> course.title(), (left, right) -> left));

        return summaries.stream()
                .map(summary -> new CoursePerformance(summary.courseId(),
                        titles.getOrDefault(summary.courseId(), "دوره نامشخص"),
                        summary.assessmentCount(), summary.bestAttemptCount(),
                        summary.passedAttemptCount(), summary.averageScorePercent(),
                        summary.passRatePercent()))
                .sorted(java.util.Comparator.comparing(CoursePerformance::averageScorePercent,
                        java.util.Comparator.nullsLast(java.util.Comparator.reverseOrder())))
                .toList();
    }

    public record CoursePerformance(String courseId, String courseTitle, long assessmentCount,
                                    long bestAttemptCount, long passedAttemptCount,
                                    java.math.BigDecimal averageScorePercent,
                                    java.math.BigDecimal passRatePercent) {}
}
