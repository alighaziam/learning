package io.prouzal.learning.application;

import io.prouzal.learning.api.dto.*;
import io.prouzal.learning.application.port.CurrentLearner;
import io.prouzal.learning.application.port.PublishedCourseLookup;
import io.prouzal.learning.application.port.PublishedLessonLookup;
import io.prouzal.learning.domain.model.EnrollmentStatus;
import io.prouzal.learning.infrastructure.persistence.entity.EnrollmentEntity;
import io.prouzal.learning.infrastructure.persistence.entity.LessonProgressEntity;
import io.prouzal.learning.infrastructure.persistence.repository.EnrollmentRepository;
import io.prouzal.learning.infrastructure.persistence.repository.LessonProgressRepository;
import io.prouzal.learning.infrastructure.persistence.specification.EnrollmentSpecifications;
import io.prouzal.kernel.outbox.OutboxService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.util.Set;

@Service
public class LearningService {
    private static final Set<String> SORT_FIELDS = Set.of("enrolledAt", "updatedAt", "status", "courseId");

    private final EnrollmentRepository enrollments;
    private final LessonProgressRepository progress;
    private final CurrentLearner learner;
    private final PublishedCourseLookup courses;
    private final PublishedLessonLookup lessons;
    private final Clock clock;
    private final OutboxService outbox;

    @Autowired
    public LearningService(EnrollmentRepository enrollments,
                           LessonProgressRepository progress,
                           CurrentLearner learner,
                           PublishedCourseLookup courses,
                           PublishedLessonLookup lessons,
                           OutboxService outbox) {
        this(enrollments, progress, learner, courses, lessons, Clock.systemUTC(), outbox);
    }

    LearningService(EnrollmentRepository enrollments,
                    LessonProgressRepository progress,
                    CurrentLearner learner,
                    PublishedCourseLookup courses,
                    PublishedLessonLookup lessons,
                    Clock clock) {
        this(enrollments, progress, learner, courses, lessons, clock, null);
    }

    LearningService(EnrollmentRepository enrollments,
                    LessonProgressRepository progress,
                    CurrentLearner learner,
                    PublishedCourseLookup courses,
                    PublishedLessonLookup lessons,
                    Clock clock,
                    OutboxService outbox) {
        this.enrollments = enrollments;
        this.progress = progress;
        this.learner = learner;
        this.courses = courses;
        this.lessons = lessons;
        this.clock = clock;
        this.outbox = outbox;
    }

    @Transactional
    public EnrollmentResponse enroll(String courseId) {
        String subject = learner.subject();
        if (subject == null || subject.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Learner identity is missing");
        }
        if (!courses.isPublished(courseId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Published course not found");
        }
        var existing = enrollments.findByLearnerSubjectAndCourseId(subject, courseId);
        if (existing.isPresent()) {
            var enrollment = existing.get();
            if (enrollment.getStatus() == EnrollmentStatus.CANCELLED) {
                enrollment.reactivate(clock.instant());
                enrollments.save(enrollment);
                recordEvent(enrollment, "enrollment.created", null);
            }
            return response(enrollment);
        }
        EnrollmentEntity created = enrollments.save(new EnrollmentEntity(subject, courseId, clock.instant()));
        recordEvent(created, "enrollment.created", null);
        return response(created);
    }

    @Transactional(readOnly = true)
    public EnrollmentPageResponse search(EnrollmentStatus status, String q, int page, int size,
                                         String sort, Sort.Direction direction) {
        if (page < 0 || size < 1 || size > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "page must be >= 0 and size between 1 and 100");
        }
        if (!SORT_FIELDS.contains(sort)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported sort field");
        }
        var result = enrollments.findAll(
                EnrollmentSpecifications.forLearner(learner.subject())
                        .and(EnrollmentSpecifications.hasStatus(status))
                        .and(EnrollmentSpecifications.matchingText(q)),
                PageRequest.of(page, size, Sort.by(direction, sort).and(Sort.by("id"))));
        return new EnrollmentPageResponse(
                result.getContent().stream().map(this::response).toList(),
                result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public EnrollmentResponse get(String id) {
        return response(owned(id));
    }

    @Transactional
    public EnrollmentResponse cancel(String id) {
        var enrollment = owned(id);
        if (enrollment.getStatus() == EnrollmentStatus.COMPLETED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Completed enrollment cannot be cancelled");
        }
        enrollment.cancel(clock.instant());
        enrollments.save(enrollment);
        recordEvent(enrollment, "enrollment.cancelled", null);
        return response(enrollment);
    }

    @Transactional
    public LessonProgressResponse record(String id, RecordLessonProgressRequest request) {
        var enrollment = owned(id);
        if (enrollment.getStatus() != EnrollmentStatus.ACTIVE) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Progress can only be changed for an active enrollment");
        }
        if (!lessons.isPublished(enrollment.getCourseId(), request.lessonId())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                    "Published lesson not found in this course");
        }

        var now = clock.instant();
        var item = progress.findByEnrollmentIdAndLessonId(id, request.lessonId())
                .map(existing -> {
                    existing.update(request.positionSeconds(), request.completed(), now);
                    return existing;
                })
                .orElseGet(() -> new LessonProgressEntity(
                        id, request.lessonId(), request.positionSeconds(), request.completed(), now));

        progress.save(item);
        EnrollmentStatus previousStatus = enrollment.getStatus();
        enrollment.recordProgress(request.lessonId(), request.completed(), now);

        var publishedLessonIds = lessons.publishedLessonIds(enrollment.getCourseId());
        if (!publishedLessonIds.isEmpty()) {
            long completedPublishedLessons = progress.countByEnrollmentIdAndLessonIdInAndCompletedTrue(
                    id, publishedLessonIds);
            if (completedPublishedLessons >= publishedLessonIds.size()) {
                enrollment.complete(now);
            }
        }

        enrollments.save(enrollment);
        recordEvent(enrollment, "lesson.progress.recorded", request.lessonId());
        if (previousStatus != EnrollmentStatus.COMPLETED
                && enrollment.getStatus() == EnrollmentStatus.COMPLETED) {
            recordEvent(enrollment, "enrollment.completed", request.lessonId());
        }
        return new LessonProgressResponse(
                item.getLessonId(), item.isCompleted(), item.getLastPositionSeconds(), item.getUpdatedAt());
    }

    @Transactional(readOnly = true)
    public java.util.List<LessonProgressResponse> progress(String id) {
        owned(id);
        return progress.findAllByEnrollmentIdOrderByUpdatedAtDesc(id).stream()
                .map(p -> new LessonProgressResponse(
                        p.getLessonId(), p.isCompleted(), p.getLastPositionSeconds(), p.getUpdatedAt()))
                .toList();
    }

    /**
     * Privacy-safe course enrollment snapshot and activity summary.
     * Enrollment state and progress activity are aggregated by Learning-owned repositories.
     */
    @Transactional(readOnly = true)
    public java.util.List<CourseEnrollmentAnalytics> courseEnrollmentAnalytics(java.time.Instant from,
                                                                                 java.time.Instant to) {
        if (from == null || to == null || !from.isBefore(to)) {
            throw new IllegalArgumentException("The from instant must be before the to instant");
        }
        java.util.Map<String, long[]> totals = new java.util.HashMap<>();
        for (var row : enrollments.summarizeCourseEnrollmentStatus(from, to)) {
            long[] values = totals.computeIfAbsent(row.getCourseId(), ignored -> new long[5]);
            values[0] += row.getEnrollmentCount();
            values[4] += row.getNewEnrollmentCount();
            switch (row.getStatus()) {
                case ACTIVE -> values[1] += row.getEnrollmentCount();
                case COMPLETED -> values[2] += row.getEnrollmentCount();
                case CANCELLED -> values[3] += row.getEnrollmentCount();
            }
        }
        for (var row : progress.summarizeCourseProgressActivity(from, to, EnrollmentStatus.CANCELLED)) {
            long[] values = totals.computeIfAbsent(row.getCourseId(), ignored -> new long[5]);
            values[5 - 1] = values[5 - 1]; // keep the status/new-enrollment tuple stable
        }
        java.util.Map<String, Long> activity = progress.summarizeCourseProgressActivity(from, to,
                        EnrollmentStatus.CANCELLED).stream()
                .collect(java.util.stream.Collectors.toMap(
                        LessonProgressRepository.CourseProgressActivity::getCourseId,
                        LessonProgressRepository.CourseProgressActivity::getEnrollmentCount));
        return totals.entrySet().stream()
                .map(entry -> new CourseEnrollmentAnalytics(entry.getKey(),
                        entry.getValue()[0], entry.getValue()[1], entry.getValue()[2], entry.getValue()[3],
                        entry.getValue()[4], activity.getOrDefault(entry.getKey(), 0L)))
                .sorted(java.util.Comparator.comparing(CourseEnrollmentAnalytics::courseId))
                .toList();
    }

    private void recordEvent(EnrollmentEntity enrollment, String eventType, String lessonId) {
        if (outbox == null) return;
        String payload = lessonId == null
                ? "{\"enrollmentId\":\"" + enrollment.getId() + "\"}"
                : "{\"enrollmentId\":\"" + enrollment.getId() + "\",\"courseId\":\""
                    + enrollment.getCourseId() + "\",\"lessonId\":\"" + lessonId + "\"}";
        outbox.append("ENROLLMENT", enrollment.getId(), eventType, payload);
    }

    private EnrollmentEntity owned(String id) {
        return enrollments.findByIdAndLearnerSubject(id, learner.subject())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Enrollment not found"));
    }

    private EnrollmentResponse response(EnrollmentEntity enrollment) {
        return new EnrollmentResponse(
                enrollment.getId(), enrollment.getCourseId(), enrollment.getStatus(), enrollment.getLastLessonId(),
                progress.countByEnrollmentIdAndCompletedTrue(enrollment.getId()),
                enrollment.getEnrolledAt(), enrollment.getUpdatedAt(), enrollment.getVersion());
    }
}
