package io.prouzal.learning.application;

import io.prouzal.kernel.audit.AuditService;
import io.prouzal.kernel.outbox.OutboxService;
import io.prouzal.learning.application.port.ClassroomOfferingAccess;
import io.prouzal.learning.application.port.CurrentLearner;
import io.prouzal.learning.application.port.PublishedCourseLookup;
import io.prouzal.learning.application.port.PublishedLessonLookup;
import io.prouzal.learning.domain.model.EnrollmentStatus;
import io.prouzal.learning.infrastructure.persistence.entity.EnrollmentEntity;
import io.prouzal.learning.infrastructure.persistence.repository.EnrollmentRepository;
import io.prouzal.learning.infrastructure.persistence.repository.EnrollmentStatusHistoryRepository;
import io.prouzal.learning.infrastructure.persistence.repository.LessonProgressRepository;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class LearningEnrollmentAuditTest {
    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");
    private static final String LEARNER = "learner-subject";
    private static final String COURSE = "course-1";

    @Test
    void auditsNewEnrollmentCreationInTheBusinessTransaction() {
        var enrollments = mock(EnrollmentRepository.class);
        var progress = mock(LessonProgressRepository.class);
        var learner = mock(CurrentLearner.class);
        var courses = mock(PublishedCourseLookup.class);
        var lessons = mock(PublishedLessonLookup.class);
        var audit = mock(AuditService.class);
        when(learner.subject()).thenReturn(LEARNER);
        when(courses.isPublished(COURSE)).thenReturn(true);
        when(enrollments.findByLearnerSubjectAndCourseIdAndOfferingIdIsNull(LEARNER, COURSE))
                .thenReturn(Optional.empty());
        when(enrollments.save(any(EnrollmentEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));
        var service = service(enrollments, progress, learner, courses, lessons, audit);

        service.enroll(COURSE);

        verify(audit).record(eq(LEARNER), eq("ENROLLMENT_STATUS_CHANGED"), eq("ENROLLMENT"),
                anyString(), eq("SUCCESS"), isNull(), contains("from=NONE;to=ACTIVE"));
    }

    @Test
    void auditsCancellationOnlyWhenStatusActuallyChanges() {
        var enrollments = mock(EnrollmentRepository.class);
        var progress = mock(LessonProgressRepository.class);
        var learner = mock(CurrentLearner.class);
        var courses = mock(PublishedCourseLookup.class);
        var lessons = mock(PublishedLessonLookup.class);
        var audit = mock(AuditService.class);
        var enrollment = new EnrollmentEntity(LEARNER, COURSE, NOW.minusSeconds(10));
        when(learner.subject()).thenReturn(LEARNER);
        when(enrollments.findWithLockByIdAndLearnerSubject(enrollment.getId(), LEARNER))
                .thenReturn(Optional.of(enrollment));
        when(enrollments.save(enrollment)).thenReturn(enrollment);
        var service = service(enrollments, progress, learner, courses, lessons, audit);

        service.cancel(enrollment.getId());
        service.cancel(enrollment.getId());

        verify(audit, times(1)).record(eq(LEARNER), eq("ENROLLMENT_STATUS_CHANGED"), eq("ENROLLMENT"),
                eq(enrollment.getId()), eq("SUCCESS"), isNull(), contains("from=ACTIVE;to=CANCELLED"));
    }

    @Test
    void auditsReactivationOfCancelledEnrollment() {
        var enrollments = mock(EnrollmentRepository.class);
        var progress = mock(LessonProgressRepository.class);
        var learner = mock(CurrentLearner.class);
        var courses = mock(PublishedCourseLookup.class);
        var lessons = mock(PublishedLessonLookup.class);
        var audit = mock(AuditService.class);
        var enrollment = new EnrollmentEntity(LEARNER, COURSE, NOW.minusSeconds(10));
        enrollment.cancel(NOW.minusSeconds(5));
        when(learner.subject()).thenReturn(LEARNER);
        when(courses.isPublished(COURSE)).thenReturn(true);
        when(enrollments.findByLearnerSubjectAndCourseIdAndOfferingIdIsNull(LEARNER, COURSE))
                .thenReturn(Optional.of(enrollment));
        when(enrollments.save(enrollment)).thenReturn(enrollment);
        var service = service(enrollments, progress, learner, courses, lessons, audit);

        service.enroll(COURSE);

        verify(audit).record(eq(LEARNER), eq("ENROLLMENT_STATUS_CHANGED"), eq("ENROLLMENT"),
                eq(enrollment.getId()), eq("SUCCESS"), isNull(), contains("from=CANCELLED;to=ACTIVE"));
    }

    private LearningService service(EnrollmentRepository enrollments, LessonProgressRepository progress,
                                    CurrentLearner learner, PublishedCourseLookup courses,
                                    PublishedLessonLookup lessons, AuditService audit) {
        return new LearningService(enrollments, progress, learner, courses, lessons,
                Clock.fixed(NOW, ZoneOffset.UTC), mock(OutboxService.class),
                mock(ClassroomOfferingAccess.class), mock(EnrollmentStatusHistoryRepository.class), audit);
    }
}
