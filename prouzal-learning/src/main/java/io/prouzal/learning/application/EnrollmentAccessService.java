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
    public boolean canAccess(String learnerSubject, String courseId) {
        return enrollments.findByLearnerSubjectAndCourseId(learnerSubject, courseId)
                .map(enrollment -> enrollment.getStatus() != EnrollmentStatus.CANCELLED)
                .orElse(false);
    }
}
