package io.prouzal.assessment.api.dto;

import java.math.BigDecimal;

/** Privacy-safe assessment outcomes for one classroom offering. */
public record OfferingAssessmentPerformanceSummary(
        String offeringId,
        long assessmentCount,
        long participantCount,
        long bestAttemptCount,
        long passedAttemptCount,
        BigDecimal averageScorePercent,
        BigDecimal passRatePercent) { }
