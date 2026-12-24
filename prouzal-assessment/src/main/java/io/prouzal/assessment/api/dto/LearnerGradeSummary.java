package io.prouzal.assessment.api.dto;

import java.math.BigDecimal;

/**
 * Read-only grade aggregate for a learner, grouped by course.
 * The Assessment bounded context owns the calculation and attempt-selection policy.
 */
public record LearnerGradeSummary(String courseId, long assessmentCount,
                                  long earnedPoints, long totalPoints,
                                  BigDecimal percentage) {}
