package io.prouzal.analytics.application;

import java.time.Instant;

public record EducationalAnalyticsSummary(
        Instant from,
        Instant to,
        long enrollmentCreatedEvents,
        long enrollmentCompletedEvents,
        long activeEnrollmentsWithProgress,
        long lessonProgressEvents,
        long assessmentAttemptsStarted,
        long assessmentAttemptsSubmitted
) {}
