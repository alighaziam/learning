package io.prouzal.learning.application;

import io.prouzal.learning.infrastructure.persistence.entity.EnrollmentEntity;
import io.prouzal.learning.infrastructure.persistence.repository.EnrollmentRepository;
import io.prouzal.learning.infrastructure.persistence.repository.LessonProgressRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
@Transactional(readOnly = true)
public class AdminLearnerProgressQueryService {
    private final EnrollmentRepository enrollments;
    private final LessonProgressRepository progress;

    public AdminLearnerProgressQueryService(EnrollmentRepository enrollments,
                                            LessonProgressRepository progress) {
        this.enrollments = enrollments;
        this.progress = progress;
    }

    public Page<LearnerCourseProgress> findByLearnerSubject(String learnerSubject, int page, int size) {
        if (learnerSubject == null || learnerSubject.isBlank()) {
            throw new IllegalArgumentException("Learner subject is required");
        }
        if (page < 0 || size < 1 || size > 50) {
            throw new IllegalArgumentException("Invalid page or size");
        }
        return enrollments.findByLearnerSubject(learnerSubject,
                        PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "updatedAt")
                                .and(Sort.by(Sort.Direction.ASC, "id"))))
                .map(enrollment -> new LearnerCourseProgress(enrollment.getCourseId(),
                        enrollment.getStatus().name(),
                        progress.countByEnrollmentIdAndCompletedTrue(enrollment.getId()),
                        enrollment.getUpdatedAt()));
    }

    public record LearnerCourseProgress(String courseId, String status,
                                        long completedLessons, Instant updatedAt) {}
}
