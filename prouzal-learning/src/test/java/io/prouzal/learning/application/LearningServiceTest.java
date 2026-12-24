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
        lenient().when(learner.subject()).thenReturn(LEARNER);
        lenient().when(enrollments.findByIdAndLearnerSubject(ENROLLMENT_ID, LEARNER))
                .thenReturn(Optional.of(enrollment));
    }

    @Test
    void completesEnrollmentOnlyWhenEveryPublishedLessonIsCompleted() {
        stubProgressWrite("lesson-1");
        when(lessons.isPublished(COURSE, "lesson-1")).thenReturn(true);
        when(lessons.publishedLessonIds(COURSE)).thenReturn(java.util.Set.of("lesson-1", "lesson-2"));
        when(progress.countByEnrollmentIdAndLessonIdInAndCompletedTrue(ENROLLMENT_ID, java.util.Set.of("lesson-1", "lesson-2"))).thenReturn(1L);

        service.record(ENROLLMENT_ID, new RecordLessonProgressRequest("lesson-1", 90, true));

        assertThat(enrollment.getStatus()).isEqualTo(EnrollmentStatus.ACTIVE);
        verify(enrollments).save(enrollment);
    }

    @Test
    void completesEnrollmentWhenCompletedProgressCoversAllPublishedLessons() {
        stubProgressWrite("lesson-2");
        when(lessons.isPublished(COURSE, "lesson-2")).thenReturn(true);
        when(lessons.publishedLessonIds(COURSE)).thenReturn(java.util.Set.of("lesson-1", "lesson-2"));
        when(progress.countByEnrollmentIdAndLessonIdInAndCompletedTrue(ENROLLMENT_ID, java.util.Set.of("lesson-1", "lesson-2"))).thenReturn(2L);

        service.record(ENROLLMENT_ID, new RecordLessonProgressRequest("lesson-2", 120, true));

        assertThat(enrollment.getStatus()).isEqualTo(EnrollmentStatus.COMPLETED);
        verify(enrollments).save(enrollment);
    }

    @Test
    void doesNotCompleteAnEnrollmentWhenCourseHasNoPublishedLessons() {
        stubProgressWrite("lesson-1");
        when(lessons.isPublished(COURSE, "lesson-1")).thenReturn(true);
        when(lessons.publishedLessonIds(COURSE)).thenReturn(java.util.Set.of());

        service.record(ENROLLMENT_ID, new RecordLessonProgressRequest("lesson-1", 10, false));

        assertThat(enrollment.getStatus()).isEqualTo(EnrollmentStatus.ACTIVE);
    }

    @Test
    void combinesCourseEnrollmentStatusAndActivityWithoutExposingLearnerIdentity() {
        var active = mock(EnrollmentRepository.CourseStatusCount.class);
        when(active.getCourseId()).thenReturn("course-1");
        when(active.getStatus()).thenReturn(EnrollmentStatus.ACTIVE);
        when(active.getEnrollmentCount()).thenReturn(8L);
        when(active.getNewEnrollmentCount()).thenReturn(3L);
        var completed = mock(EnrollmentRepository.CourseStatusCount.class);
        when(completed.getCourseId()).thenReturn("course-1");
        when(completed.getStatus()).thenReturn(EnrollmentStatus.COMPLETED);
        when(completed.getEnrollmentCount()).thenReturn(2L);
        when(completed.getNewEnrollmentCount()).thenReturn(0L);
        var cancelled = mock(EnrollmentRepository.CourseStatusCount.class);
        when(cancelled.getCourseId()).thenReturn("course-1");
        when(cancelled.getStatus()).thenReturn(EnrollmentStatus.CANCELLED);
        when(cancelled.getEnrollmentCount()).thenReturn(1L);
        when(cancelled.getNewEnrollmentCount()).thenReturn(1L);
        when(enrollments.summarizeCourseEnrollmentStatus(NOW.minusSeconds(100), NOW))
                .thenReturn(java.util.List.of(active, completed, cancelled));
        var activity = mock(LessonProgressRepository.CourseProgressActivity.class);
        when(activity.getCourseId()).thenReturn("course-1");
        when(activity.getEnrollmentCount()).thenReturn(6L);
        when(progress.summarizeCourseProgressActivity(NOW.minusSeconds(100), NOW, EnrollmentStatus.CANCELLED))
                .thenReturn(java.util.List.of(activity));

        var result = service.courseEnrollmentAnalytics(NOW.minusSeconds(100), NOW);

        assertThat(result).singleElement().satisfies(summary -> {
            assertThat(summary.courseId()).isEqualTo("course-1");
            assertThat(summary.totalEnrollments()).isEqualTo(11);
            assertThat(summary.activeEnrollments()).isEqualTo(8);
            assertThat(summary.completedEnrollments()).isEqualTo(2);
            assertThat(summary.cancelledEnrollments()).isEqualTo(1);
            assertThat(summary.newEnrollmentsInPeriod()).isEqualTo(4);
            assertThat(summary.enrollmentsWithProgressInPeriod()).isEqualTo(6);
        });
    }

    @Test
    void rejectsInvalidCourseEnrollmentAnalyticsRange() {
        assertThatThrownBy(() -> service.courseEnrollmentAnalytics(NOW, NOW))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(enrollments, progress);
    }

    private void stubProgressWrite(String lessonId) {
        when(progress.findByEnrollmentIdAndLessonId(ENROLLMENT_ID, lessonId)).thenReturn(Optional.empty());
        when(progress.save(any(LessonProgressEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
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
