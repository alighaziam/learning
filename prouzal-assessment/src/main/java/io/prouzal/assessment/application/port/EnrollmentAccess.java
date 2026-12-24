package io.prouzal.assessment.application.port;

import java.util.Optional;

public interface EnrollmentAccess {
    boolean canAccess(String learnerSubject, String courseId);

    default boolean canAccess(String learnerSubject, String courseId, String offeringId) {
        return canAccess(learnerSubject, courseId)
                && offeringId(learnerSubject, courseId).filter(offeringId::equals).isPresent();
    }

    /**
     * Immutable classroom offering captured by the active course enrollment, if any.
     * Legacy and open-course enrollments intentionally return empty.
     */
    default Optional<String> offeringId(String learnerSubject, String courseId) {
        return Optional.empty();
    }
}
