package io.prouzal.app.analytics;

import io.prouzal.assessment.api.dto.OfferingAssessmentPerformanceSummary;
import io.prouzal.assessment.application.AssessmentService;
import io.prouzal.catalog.application.CourseCatalogService;
import io.prouzal.learning.api.dto.OfferingEnrollmentAnalytics;
import io.prouzal.learning.application.LearningService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@PreAuthorize("hasRole('ADMIN')")
@RequestMapping("/api/v1/admin/analytics")
public class AdminClassroomOutcomeAnalyticsController {
    private static final Duration MAX_RANGE = Duration.ofDays(366);
    private final JdbcTemplate jdbc;
    private final LearningService learning;
    private final AssessmentService assessment;
    private final CourseCatalogService courses;

    public AdminClassroomOutcomeAnalyticsController(JdbcTemplate jdbc, LearningService learning,
                                                     AssessmentService assessment, CourseCatalogService courses) {
        this.jdbc = jdbc;
        this.learning = learning;
        this.assessment = assessment;
        this.courses = courses;
    }

    @GetMapping("/classroom-outcomes")
    public List<ClassroomOutcomeSummary> classroomOutcomes(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
        validateRange(from, to);
        Map<String, Metrics> metrics = new LinkedHashMap<>();
        List<Map<String, Object>> offeringRows = jdbc.queryForList("""
                SELECT o.ID OFFERING_ID, o.COURSE_ID, o.STATUS OFFERING_STATUS,
                       c.ID CLASSROOM_ID, c.TITLE CLASSROOM_TITLE, c.GRADE_CODE,
                       ay.TITLE ACADEMIC_YEAR_TITLE
                  FROM SCHOOL_CLASSROOM_OFFERINGS o
                  JOIN SCHOOL_CLASSROOMS c ON c.ID=o.CLASSROOM_ID
                  JOIN SCHOOL_ACADEMIC_YEARS ay ON ay.ID=c.ACADEMIC_YEAR_ID
                 ORDER BY ay.STARTS_ON DESC, c.TITLE, o.COURSE_ID, o.ID
                """);
        for (Map<String, Object> row : offeringRows) {
            Metrics value = new Metrics();
            value.offeringId = string(row, "OFFERING_ID");
            value.courseId = string(row, "COURSE_ID");
            value.offeringStatus = string(row, "OFFERING_STATUS");
            value.classroomId = string(row, "CLASSROOM_ID");
            value.classroomTitle = string(row, "CLASSROOM_TITLE");
            value.gradeCode = string(row, "GRADE_CODE");
            value.academicYearTitle = string(row, "ACADEMIC_YEAR_TITLE");
            metrics.put(value.offeringId, value);
        }

        for (OfferingEnrollmentAnalytics row : learning.offeringEnrollmentAnalytics(from, to)) {
            Metrics value = metrics.get(row.offeringId());
            if (value == null) continue;
            value.activeEnrollments = row.activeEnrollments();
            value.completedEnrollments = row.completedEnrollments();
            value.cancelledEnrollments = row.cancelledEnrollments();
            value.enrollmentsWithProgressInPeriod = row.enrollmentsWithProgressInPeriod();
        }

        for (OfferingAssessmentPerformanceSummary row : assessment.offeringPerformanceSummaries(from, to)) {
            Metrics value = metrics.get(row.offeringId());
            if (value == null) continue;
            value.assessmentCount = row.assessmentCount();
            value.assessmentParticipants = row.participantCount();
            value.bestAttemptCount = row.bestAttemptCount();
            value.passedAttemptCount = row.passedAttemptCount();
            value.averageScorePercent = row.averageScorePercent();
            value.passRatePercent = row.passRatePercent();
        }

        if (metrics.isEmpty()) return List.of();
        List<String> courseIds = metrics.values().stream().map(value -> value.courseId).distinct().toList();
        Map<String, String> titles = courses.findSummariesByIds(courseIds, null).stream()
                .collect(Collectors.toMap(course -> course.id(), course -> course.title(), (left, right) -> left));

        return metrics.values().stream().map(value -> new ClassroomOutcomeSummary(
                value.offeringId, value.classroomId, value.classroomTitle, value.gradeCode,
                value.academicYearTitle, value.courseId, titles.getOrDefault(value.courseId, "دوره نامشخص"),
                value.offeringStatus, value.activeEnrollments, value.completedEnrollments,
                value.cancelledEnrollments, value.enrollmentsWithProgressInPeriod,
                rate(value.completedEnrollments, value.activeEnrollments + value.completedEnrollments),
                rate(value.enrollmentsWithProgressInPeriod, value.activeEnrollments + value.completedEnrollments),
                value.assessmentCount, value.assessmentParticipants, value.bestAttemptCount,
                value.passedAttemptCount, value.averageScorePercent, value.passRatePercent))
                .sorted(java.util.Comparator.comparing(ClassroomOutcomeSummary::academicYearTitle)
                        .thenComparing(ClassroomOutcomeSummary::classroomTitle)
                        .thenComparing(ClassroomOutcomeSummary::courseTitle)
                        .thenComparing(ClassroomOutcomeSummary::offeringId))
                .toList();
    }

    private static void validateRange(Instant from, Instant to) {
        Instant now = Instant.now();
        if (from == null || to == null || !from.isBefore(to) || to.isAfter(now.plusSeconds(60))
                || Duration.between(from, to).compareTo(MAX_RANGE) > 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Date range must be valid, not in the future, and no longer than 366 days");
        }
    }

    private static BigDecimal rate(long numerator, long denominator) {
        return denominator == 0 ? null : BigDecimal.valueOf(numerator).multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(denominator), 2, RoundingMode.HALF_UP);
    }

    private static String string(Map<String, Object> row, String key) {
        Object value = row.get(key);
        return value == null ? "" : value.toString();
    }

    private static final class Metrics {
        String offeringId, courseId, offeringStatus, classroomId, classroomTitle, gradeCode, academicYearTitle;
        long activeEnrollments, completedEnrollments, cancelledEnrollments, enrollmentsWithProgressInPeriod;
        long assessmentCount, assessmentParticipants, bestAttemptCount, passedAttemptCount;
        BigDecimal averageScorePercent, passRatePercent;
    }

    public record ClassroomOutcomeSummary(
            String offeringId, String classroomId, String classroomTitle, String gradeCode,
            String academicYearTitle, String courseId, String courseTitle, String offeringStatus,
            long activeEnrollments, long completedEnrollments, long cancelledEnrollments,
            long enrollmentsWithProgressInPeriod, BigDecimal completionRatePercent,
            BigDecimal progressActivityRatePercent, long assessmentCount, long assessmentParticipants,
            long bestAttemptCount, long passedAttemptCount, BigDecimal averageScorePercent,
            BigDecimal passRatePercent) { }
}
