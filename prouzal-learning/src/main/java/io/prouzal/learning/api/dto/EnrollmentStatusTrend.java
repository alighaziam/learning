package io.prouzal.learning.api.dto;

import java.time.LocalDate;

/**
 * Daily enrollment status transitions; ACTIVE includes initial activation and reactivation.
 */
public record EnrollmentStatusTrend(
        LocalDate date,
        long activatedCount,
        long completedCount,
        long cancelledCount) {
}
