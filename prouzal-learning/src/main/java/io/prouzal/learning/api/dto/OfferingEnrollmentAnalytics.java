package io.prouzal.learning.api.dto;

/** Privacy-safe enrollment and activity aggregate for one classroom offering. */
public record OfferingEnrollmentAnalytics(
        String offeringId,
        long activeEnrollments,
        long completedEnrollments,
        long cancelledEnrollments,
        long enrollmentsWithProgressInPeriod) { }
