package io.prouzal.assessment.api.dto;

import java.math.BigDecimal;

/**
 * Privacy-preserving assessment performance aggregate for one course.
 * Counts represent the best submitted attempt per learner and assessment
 * within the selected submission interval.
 */
public record CourseAssessmentPerformanceSummary(
        String courseId,
        long assessmentCount,
        long bestAttemptCount,
        long passedAttemptCount,
        BigDecimal averageScorePercent,
        BigDecimal passRatePercent) {}
