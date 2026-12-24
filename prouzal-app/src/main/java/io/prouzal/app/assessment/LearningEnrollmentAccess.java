package io.prouzal.app.assessment;

import io.prouzal.assessment.application.port.EnrollmentAccess;
import io.prouzal.learning.application.EnrollmentAccessService;
import org.springframework.stereotype.Component;

@Component
public class LearningEnrollmentAccess implements EnrollmentAccess {
    private final EnrollmentAccessService enrollments;

    public LearningEnrollmentAccess(EnrollmentAccessService enrollments) {
        this.enrollments = enrollments;
    }

    @Override
    public boolean canAccess(String learnerSubject, String courseId) {
        return enrollments.canAccess(learnerSubject, courseId);
    }

    @Override
    public boolean canAccess(String learnerSubject, String courseId, String offeringId) {
        return enrollments.canAccess(learnerSubject, courseId, offeringId);
    }

    @Override
    public java.util.Optional<String> offeringId(String learnerSubject, String courseId) {
        return enrollments.offeringId(learnerSubject, courseId);
    }
}
