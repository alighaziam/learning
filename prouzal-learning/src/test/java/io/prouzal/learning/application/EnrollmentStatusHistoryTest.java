package io.prouzal.learning.application;

import io.prouzal.learning.application.port.CurrentLearner;
import io.prouzal.learning.application.port.PublishedCourseLookup;
import io.prouzal.learning.application.port.PublishedLessonLookup;
import io.prouzal.learning.domain.model.EnrollmentStatus;
import io.prouzal.learning.infrastructure.persistence.entity.EnrollmentEntity;
import io.prouzal.learning.infrastructure.persistence.entity.EnrollmentStatusHistoryEntity;
import io.prouzal.learning.infrastructure.persistence.repository.EnrollmentRepository;
import io.prouzal.learning.infrastructure.persistence.repository.EnrollmentStatusHistoryRepository;
import io.prouzal.learning.infrastructure.persistence.repository.LessonProgressRepository;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

class EnrollmentStatusHistoryTest {
    private static final Instant NOW = Instant.parse("2026-03-10T12:00:00Z");

    @Test
    void recordsInitialActiveStatusForNewEnrollment() {
        var enrollments = mock(EnrollmentRepository.class);
        var progress = mock(LessonProgressRepository.class);
        var learner = mock(CurrentLearner.class);
        var courses = mock(PublishedCourseLookup.class);
        var lessons = mock(PublishedLessonLookup.class);
        var history = mock(EnrollmentStatusHistoryRepository.class);
        when(learner.subject()).thenReturn("learner-1");
        when(courses.isPublished("course-1")).thenReturn(true);
        when(enrollments.findByLearnerSubjectAndCourseIdAndOfferingIdIsNull("learner-1", "course-1"))
                .thenReturn(Optional.empty());
        when(enrollments.save(any(EnrollmentEntity.class))).thenAnswer(call -> call.getArgument(0));
        var service = new LearningService(enrollments, progress, learner, courses, lessons,
                Clock.fixed(NOW, ZoneOffset.UTC), null, null, history);

        service.enroll("course-1");

        verify(history).save(argThat(row -> row.getStatus() == EnrollmentStatus.ACTIVE
                && row.getCourseId().equals("course-1")
                && row.getEffectiveAt().equals(NOW)));
    }


    @Test
    void recordsReactivationAsAnotherActiveTransition() {
        var enrollments = mock(EnrollmentRepository.class);
        var progress = mock(LessonProgressRepository.class);
        var learner = mock(CurrentLearner.class);
        var courses = mock(PublishedCourseLookup.class);
        var lessons = mock(PublishedLessonLookup.class);
        var history = mock(EnrollmentStatusHistoryRepository.class);
        var enrollment = new EnrollmentEntity("learner-1", "course-1", NOW.minusSeconds(60));
        enrollment.cancel(NOW.minusSeconds(30));
        when(learner.subject()).thenReturn("learner-1");
        when(courses.isPublished("course-1")).thenReturn(true);
        when(enrollments.findByLearnerSubjectAndCourseIdAndOfferingIdIsNull("learner-1", "course-1"))
                .thenReturn(Optional.of(enrollment));
        var service = new LearningService(enrollments, progress, learner, courses, lessons,
                Clock.fixed(NOW, ZoneOffset.UTC), null, null, history);

        service.enroll("course-1");

        assertThat(enrollment.getStatus()).isEqualTo(EnrollmentStatus.ACTIVE);
        verify(history).save(argThat(row -> row.getStatus() == EnrollmentStatus.ACTIVE
                && row.getEffectiveAt().equals(NOW)));
    }

    @Test
    void mapsDailyTransitionProjectionToPrivacySafeTrendDto() {
        var enrollments = mock(EnrollmentRepository.class);
        var progress = mock(LessonProgressRepository.class);
        var learner = mock(CurrentLearner.class);
        var courses = mock(PublishedCourseLookup.class);
        var lessons = mock(PublishedLessonLookup.class);
        var history = mock(EnrollmentStatusHistoryRepository.class);
        var projection = mock(EnrollmentStatusHistoryRepository.DailyStatusTransition.class);
        when(projection.getEventDate()).thenReturn("2026-03-10");
        when(projection.getActivatedCount()).thenReturn(5L);
        when(projection.getCompletedCount()).thenReturn(2L);
        when(projection.getCancelledCount()).thenReturn(1L);
        when(history.summarizeDailyTransitions(NOW.minusSeconds(3600), NOW)).thenReturn(java.util.List.of(projection));
        var service = new LearningService(enrollments, progress, learner, courses, lessons,
                Clock.fixed(NOW, ZoneOffset.UTC), null, null, history);

        var result = service.enrollmentStatusTrends(NOW.minusSeconds(3600), NOW);

        assertThat(result).containsExactly(new io.prouzal.learning.api.dto.EnrollmentStatusTrend(
                java.time.LocalDate.parse("2026-03-10"), 5, 2, 1));
        verify(history).summarizeDailyTransitions(NOW.minusSeconds(3600), NOW);
    }

    @Test
    void recordsCancellationOnlyWhenStatusActuallyChanges() {
        var enrollments = mock(EnrollmentRepository.class);
        var progress = mock(LessonProgressRepository.class);
        var learner = mock(CurrentLearner.class);
        var courses = mock(PublishedCourseLookup.class);
        var lessons = mock(PublishedLessonLookup.class);
        var history = mock(EnrollmentStatusHistoryRepository.class);
        var enrollment = new EnrollmentEntity("learner-1", "course-1", NOW.minusSeconds(30));
        when(learner.subject()).thenReturn("learner-1");
        when(enrollments.findWithLockByIdAndLearnerSubject(enrollment.getId(), "learner-1"))
                .thenReturn(Optional.of(enrollment));
        var service = new LearningService(enrollments, progress, learner, courses, lessons,
                Clock.fixed(NOW, ZoneOffset.UTC), null, null, history);

        service.cancel(enrollment.getId());
        service.cancel(enrollment.getId());

        assertThat(enrollment.getStatus()).isEqualTo(EnrollmentStatus.CANCELLED);
        verify(history, times(1)).save(any(EnrollmentStatusHistoryEntity.class));
        verify(history).save(argThat(row -> row.getStatus() == EnrollmentStatus.CANCELLED
                && row.getEffectiveAt().equals(NOW)));
    }

    @Test
    void recordsCompletionWhenAllPublishedLessonsBecomeComplete() {
        var enrollments = mock(EnrollmentRepository.class);
        var progress = mock(LessonProgressRepository.class);
        var learner = mock(CurrentLearner.class);
        var courses = mock(PublishedCourseLookup.class);
        var lessons = mock(PublishedLessonLookup.class);
        var history = mock(EnrollmentStatusHistoryRepository.class);
        var enrollment = new EnrollmentEntity("learner-1", "course-1", NOW.minusSeconds(30));
        when(learner.subject()).thenReturn("learner-1");
        when(enrollments.findWithLockByIdAndLearnerSubject(enrollment.getId(), "learner-1"))
                .thenReturn(Optional.of(enrollment));
        when(lessons.isPublished("course-1", "lesson-1")).thenReturn(true);
        when(lessons.publishedLessonIds("course-1")).thenReturn(Set.of("lesson-1"));
        when(progress.countByEnrollmentIdAndLessonIdInAndCompletedTrue(enrollment.getId(), Set.of("lesson-1")))
                .thenReturn(1L);
        var service = new LearningService(enrollments, progress, learner, courses, lessons,
                Clock.fixed(NOW, ZoneOffset.UTC), null, null, history);

        service.record(enrollment.getId(),
                new io.prouzal.learning.api.dto.RecordLessonProgressRequest("lesson-1", 60, true));

        assertThat(enrollment.getStatus()).isEqualTo(EnrollmentStatus.COMPLETED);
        verify(history).save(argThat(row -> row.getStatus() == EnrollmentStatus.COMPLETED
                && row.getEffectiveAt().equals(NOW)));
    }
}
