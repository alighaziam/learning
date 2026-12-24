package io.prouzal.learning.application;

import io.prouzal.learning.application.port.CurrentLearner;
import io.prouzal.learning.application.port.PublishedCourseLookup;
import io.prouzal.learning.application.port.PublishedLessonLookup;
import io.prouzal.learning.domain.model.EnrollmentStatus;
import io.prouzal.learning.infrastructure.persistence.entity.EnrollmentEntity;
import io.prouzal.learning.infrastructure.persistence.repository.EnrollmentRepository;
import io.prouzal.learning.infrastructure.persistence.repository.LessonProgressRepository;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class EnrollmentFlowTest {
    @Test
    void reenrollmentReactivatesTheExistingRecordWithoutDeletingProgress() {
        var enrollments = mock(EnrollmentRepository.class);
        var progress = mock(LessonProgressRepository.class);
        var learner = mock(CurrentLearner.class);
        var courses = mock(PublishedCourseLookup.class);
        var lessons = mock(PublishedLessonLookup.class);
        var now = Instant.parse("2026-01-01T00:00:00Z");
        var enrollment = new EnrollmentEntity("learner", "course", now.minusSeconds(20));
        enrollment.recordProgress("lesson", true, now.minusSeconds(15));
        enrollment.cancel(now.minusSeconds(10));
        when(learner.subject()).thenReturn("learner");
        when(courses.isPublished("course")).thenReturn(true);
        when(enrollments.findByLearnerSubjectAndCourseIdAndOfferingIdIsNull("learner", "course"))
                .thenReturn(Optional.of(enrollment));
        var service = new LearningService(enrollments, progress, learner, courses, lessons,
                Clock.fixed(now, ZoneOffset.UTC));

        var result = service.enroll("course");

        assertThat(result.id()).isEqualTo(enrollment.getId());
        assertThat(result.status()).isEqualTo(EnrollmentStatus.ACTIVE);
        assertThat(result.lastLessonId()).isEqualTo("lesson");
        verify(enrollments).save(enrollment);
        verify(progress, never()).deleteAll();
    }
}
