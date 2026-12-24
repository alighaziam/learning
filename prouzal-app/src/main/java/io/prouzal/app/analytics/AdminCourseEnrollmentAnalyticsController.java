package io.prouzal.app.analytics;

import io.prouzal.catalog.application.CourseCatalogService;
import io.prouzal.learning.api.dto.CourseEnrollmentAnalytics;
import io.prouzal.learning.application.LearningService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@PreAuthorize("hasRole('ADMIN')")
@RequestMapping("/api/v1/admin/analytics")
public class AdminCourseEnrollmentAnalyticsController {
    private static final Duration MAX_RANGE = Duration.ofDays(366);
    private final LearningService learning;
    private final CourseCatalogService courses;

    public AdminCourseEnrollmentAnalyticsController(LearningService learning, CourseCatalogService courses) {
        this.learning = learning;
        this.courses = courses;
    }

    @GetMapping("/course-enrollments")
    public List<CourseEnrollmentPerformance> courseEnrollments(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
        Instant now = Instant.now();
        if (from == null || to == null || !from.isBefore(to) || to.isAfter(now.plusSeconds(60))
                || Duration.between(from, to).compareTo(MAX_RANGE) > 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Date range must be valid, not in the future, and no longer than 366 days");
        }

        List<CourseEnrollmentAnalytics> summaries = learning.courseEnrollmentAnalytics(from, to);
        if (summaries.isEmpty()) {
            return List.of();
        }
        List<String> courseIds = summaries.stream().map(CourseEnrollmentAnalytics::courseId).distinct().toList();
        Map<String, String> titles = courses.findSummariesByIds(courseIds, null).stream()
                .collect(Collectors.toMap(course -> course.id(), course -> course.title(),
                        (left, right) -> left));

        return summaries.stream()
                .map(summary -> new CourseEnrollmentPerformance(summary.courseId(),
                        titles.getOrDefault(summary.courseId(), "دوره نامشخص"),
                        summary.totalEnrollments(), summary.activeEnrollments(),
                        summary.completedEnrollments(), summary.cancelledEnrollments(),
                        summary.newEnrollmentsInPeriod(), summary.enrollmentsWithProgressInPeriod(),
                        rate(summary.completedEnrollments(), summary.activeEnrollments() + summary.completedEnrollments()),
                        rate(summary.enrollmentsWithProgressInPeriod(), summary.activeEnrollments() + summary.completedEnrollments())))
                .sorted(java.util.Comparator.comparing(CourseEnrollmentPerformance::courseTitle)
                        .thenComparing(CourseEnrollmentPerformance::courseId))
                .toList();
    }

    private static BigDecimal rate(long numerator, long denominator) {
        if (denominator <= 0) return null;
        return BigDecimal.valueOf(numerator).multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(denominator), 2, RoundingMode.HALF_UP);
    }

    public record CourseEnrollmentPerformance(String courseId, String courseTitle,
                                              long totalEnrollments, long activeEnrollments,
                                              long completedEnrollments, long cancelledEnrollments,
                                              long newEnrollmentsInPeriod,
                                              long enrollmentsWithProgressInPeriod,
                                              BigDecimal completionRatePercent,
                                              BigDecimal progressActivityRatePercent) {
    }
}
