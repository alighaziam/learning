package io.prouzal.learning.application;

import io.prouzal.learning.api.dto.RecordLessonProgressRequest;
import io.prouzal.learning.application.port.CurrentLearner;
import io.prouzal.learning.application.port.PublishedCourseLookup;
import io.prouzal.learning.application.port.PublishedLessonLookup;
import io.prouzal.learning.domain.model.EnrollmentStatus;
import io.prouzal.learning.infrastructure.persistence.entity.EnrollmentEntity;
import io.prouzal.learning.infrastructure.persistence.entity.LessonProgressEntity;
import io.prouzal.learning.infrastructure.persistence.repository.EnrollmentRepository;
import io.prouzal.learning.infrastructure.persistence.repository.LessonProgressRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LearningServiceTest {
    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");
    private static final String ENROLLMENT_ID = "enrollment-1";
    private static final String LEARNER = "oidc-subject";
    private static final String COURSE = "course-1";

    @Mock EnrollmentRepository enrollments;
    @Mock LessonProgressRepository progress;
    @Mock CurrentLearner learner;
    @Mock PublishedCourseLookup courses;
    @Mock PublishedLessonLookup lessons;

    private LearningService service;
    private EnrollmentEntity enrollment;

    @BeforeEach
    void setUp() {
        service = new LearningService(enrollments, progress, learner, courses, lessons,
                Clock.fixed(NOW, ZoneOffset.UTC));
        enrollment = new EnrollmentEntity(LEARNER, COURSE, NOW);
        when(learner.subject()).thenReturn(LEARNER);
        when(enrollments.findByIdAndLearnerSubject(ENROLLMENT_ID, LEARNER))
                .thenReturn(Optional.of(enrollment));
        when(progress.findByEnrollmentIdAndLessonId(ENROLLMENT_ID, "lesson-1"))
                .thenReturn(Optional.empty());
        when(progress.findByEnrollmentIdAndLessonId(ENROLLMENT_ID, "lesson-2"))
                .thenReturn(Optional.empty());
        when(progress.save(any(LessonProgressEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void completesEnrollmentOnlyWhenEveryPublishedLessonIsCompleted() {
        when(lessons.isPublished(COURSE, "lesson-1")).thenReturn(true);
        when(lessons.countPublishedLessons(COURSE)).thenReturn(2L);
        when(progress.countByEnrollmentIdAndCompletedTrue(ENROLLMENT_ID)).thenReturn(1L);

        service.record(ENROLLMENT_ID, new RecordLessonProgressRequest("lesson-1", 90, true));

        assertThat(enrollment.getStatus()).isEqualTo(EnrollmentStatus.ACTIVE);
        verify(enrollments).save(enrollment);
    }

    @Test
    void completesEnrollmentWhenCompletedProgressCoversAllPublishedLessons() {
        when(lessons.isPublished(COURSE, "lesson-2")).thenReturn(true);
        when(lessons.countPublishedLessons(COURSE)).thenReturn(2L);
        when(progress.countByEnrollmentIdAndCompletedTrue(ENROLLMENT_ID)).thenReturn(2L);

        service.record(ENROLLMENT_ID, new RecordLessonProgressRequest("lesson-2", 120, true));

        assertThat(enrollment.getStatus()).isEqualTo(EnrollmentStatus.COMPLETED);
        verify(enrollments).save(enrollment);
    }

    @Test
    void doesNotCompleteAnEnrollmentWhenCourseHasNoPublishedLessons() {
        when(lessons.isPublished(COURSE, "lesson-1")).thenReturn(true);
        when(lessons.countPublishedLessons(COURSE)).thenReturn(0L);
        when(progress.countByEnrollmentIdAndCompletedTrue(ENROLLMENT_ID)).thenReturn(0L);

        service.record(ENROLLMENT_ID, new RecordLessonProgressRequest("lesson-1", 10, false));

        assertThat(enrollment.getStatus()).isEqualTo(EnrollmentStatus.ACTIVE);
    }

    @Test
    void rejectsProgressForCompletedEnrollment() {
        enrollment.complete(NOW);
        assertThatThrownBy(() -> service.record(ENROLLMENT_ID,
                new RecordLessonProgressRequest("lesson-1", 10, true)))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode())
                        .isEqualTo(HttpStatus.CONFLICT));
        verifyNoInteractions(lessons, progress);
    }

    @Test
    void rejectsProgressForCancelledEnrollment() {
        enrollment.cancel(NOW);
        assertThatThrownBy(() -> service.record(ENROLLMENT_ID,
                new RecordLessonProgressRequest("lesson-1", 10, true)))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode())
                        .isEqualTo(HttpStatus.CONFLICT));
        verifyNoInteractions(lessons, progress);
    }

    @Test
    void rejectsUnpublishedLessonProgress() {
        when(lessons.isPublished(COURSE, "lesson-1")).thenReturn(false);
        assertThatThrownBy(() -> service.record(ENROLLMENT_ID,
                new RecordLessonProgressRequest("lesson-1", 10, true)))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode())
                        .isEqualTo(HttpStatus.NOT_FOUND));
        verify(progress, never()).save(any(LessonProgressEntity.class));
    }
}
