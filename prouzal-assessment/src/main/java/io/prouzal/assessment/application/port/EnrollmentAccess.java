package io.prouzal.assessment.application.port;

import java.util.Optional;

public interface EnrollmentAccess {
    boolean canAccess(String learnerSubject, String courseId);

    /**
     * Immutable classroom offering captured by the active course enrollment, if any.
     * Legacy and open-course enrollments intentionally return empty.
     */
    default Optional<String> offeringId(String learnerSubject, String courseId) {
        return Optional.empty();
    }
}
