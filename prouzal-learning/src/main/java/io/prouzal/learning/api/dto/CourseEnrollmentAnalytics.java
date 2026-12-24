package io.prouzal.learning.api.dto;

/**
 * Course-level enrollment snapshot and activity during a selected interval.
 * No learner identifiers are included.
 */
public record CourseEnrollmentAnalytics(
        String courseId,
        long totalEnrollments,
        long activeEnrollments,
        long completedEnrollments,
        long cancelledEnrollments,
        long newEnrollmentsInPeriod,
        long enrollmentsWithProgressInPeriod) {
}
