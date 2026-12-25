package io.prouzal.learning.application;

import io.prouzal.learning.domain.model.EnrollmentStatus;
import io.prouzal.learning.infrastructure.persistence.entity.EnrollmentEntity;
import io.prouzal.learning.infrastructure.persistence.repository.EnrollmentRepository;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class EnrollmentAccessServiceTest {

    @Test
    void checksCourseAndOfferingAccessExcludingCancelledEnrollments() {
        var repository = mock(EnrollmentRepository.class);
        when(repository.existsByLearnerSubjectAndCourseIdAndOfferingIdAndStatusNot(
                "learner-1", "course-1", "offering-1", EnrollmentStatus.CANCELLED)).thenReturn(true);
        when(repository.existsByLearnerSubjectAndCourseIdAndStatusNot(
                "learner-1", "course-1", EnrollmentStatus.CANCELLED)).thenReturn(false);

        var service = new EnrollmentAccessService(repository);

        assertThat(service.canAccess("learner-1", "course-1", "offering-1")).isTrue();
        assertThat(service.canAccess("learner-1", "course-1")).isFalse();
    }

    @Test
    void returnsTheOnlyActiveOffering() {
        var repository = mock(EnrollmentRepository.class);
        var enrollment = new EnrollmentEntity("learner-1", "course-1", "offering-1",
                Instant.parse("2026-12-25T10:00:00Z"));
        when(repository.findAllByLearnerSubjectAndCourseIdAndStatusNotAndOfferingIdIsNotNull(
                "learner-1", "course-1", EnrollmentStatus.CANCELLED)).thenReturn(List.of(enrollment));

        assertThat(new EnrollmentAccessService(repository).offeringId("learner-1", "course-1"))
                .contains("offering-1");
    }

    @Test
    void rejectsAmbiguousMultipleActiveOfferings() {
        var repository = mock(EnrollmentRepository.class);
        var now = Instant.parse("2026-12-25T10:00:00Z");
        when(repository.findAllByLearnerSubjectAndCourseIdAndStatusNotAndOfferingIdIsNotNull(
                "learner-1", "course-1", EnrollmentStatus.CANCELLED)).thenReturn(List.of(
                new EnrollmentEntity("learner-1", "course-1", "offering-1", now),
                new EnrollmentEntity("learner-1", "course-1", "offering-2", now)));

        assertThatThrownBy(() -> new EnrollmentAccessService(repository).offeringId("learner-1", "course-1"))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(error -> ((ResponseStatusException) error).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void returnsEmptyWhenLearnerHasNoActiveOffering() {
        var repository = mock(EnrollmentRepository.class);
        when(repository.findAllByLearnerSubjectAndCourseIdAndStatusNotAndOfferingIdIsNotNull(
                "learner-1", "course-1", EnrollmentStatus.CANCELLED)).thenReturn(List.of());

        assertThat(new EnrollmentAccessService(repository).offeringId("learner-1", "course-1"))
                .isEmpty();
    }
}
