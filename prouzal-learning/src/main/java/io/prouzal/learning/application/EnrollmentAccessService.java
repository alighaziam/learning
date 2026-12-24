package io.prouzal.learning.application;

import io.prouzal.learning.domain.model.EnrollmentStatus;
import io.prouzal.learning.infrastructure.persistence.repository.EnrollmentRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EnrollmentAccessService {
    private final EnrollmentRepository enrollments;

    public EnrollmentAccessService(EnrollmentRepository enrollments) {
        this.enrollments = enrollments;
    }

    @Transactional(readOnly = true)
    public boolean canAccess(String learnerSubject, String courseId, String offeringId) {
        return enrollments.existsByLearnerSubjectAndCourseIdAndOfferingIdAndStatusNot(
                learnerSubject, courseId, offeringId, EnrollmentStatus.CANCELLED);
    }

    @Transactional(readOnly = true)
    public java.util.Optional<String> offeringId(String learnerSubject, String courseId) {
        var activeOfferings = enrollments.findAllByLearnerSubjectAndCourseIdAndStatusNotAndOfferingIdIsNotNull(
                learnerSubject, courseId, EnrollmentStatus.CANCELLED);
        if (activeOfferings.size() > 1) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.CONFLICT,
                    "Select a classroom offering when starting an assessment");
        }
        return activeOfferings.stream().findFirst().map(enrollment -> enrollment.getOfferingId());
    }

    @Transactional(readOnly = true)
    public boolean canAccess(String learnerSubject, String courseId) {
        return enrollments.existsByLearnerSubjectAndCourseIdAndStatusNot(
                learnerSubject, courseId, EnrollmentStatus.CANCELLED);
    }
}
