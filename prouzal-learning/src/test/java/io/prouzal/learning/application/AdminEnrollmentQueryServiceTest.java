package io.prouzal.learning.application;

import io.prouzal.learning.domain.model.EnrollmentStatus;
import io.prouzal.learning.infrastructure.persistence.entity.EnrollmentEntity;
import io.prouzal.learning.infrastructure.persistence.repository.EnrollmentRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AdminEnrollmentQueryServiceTest {

    @Test
    void mapsAdminEnrollmentRowsAndUsesRequestedPage() {
        var repository = mock(EnrollmentRepository.class);
        var now = Instant.parse("2026-12-25T10:00:00Z");
        var enrollment = new EnrollmentEntity("learner-1", "course-1", "offering-1", now);
        when(repository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(enrollment), PageRequest.of(1, 10), 11));

        var result = new AdminEnrollmentQueryService(repository)
                .search(1, 10, EnrollmentStatus.ACTIVE, "java");

        assertThat(result.getContent()).hasSize(1);
        assertThat(result.getContent().get(0).learnerSubject()).isEqualTo("learner-1");
        assertThat(result.getContent().get(0).courseId()).isEqualTo("course-1");
        assertThat(result.getContent().get(0).status()).isEqualTo(EnrollmentStatus.ACTIVE);
        assertThat(result.getContent().get(0).enrolledAt()).isEqualTo(now);
        assertThat(result.getNumber()).isEqualTo(1);
        verify(repository).findAll(any(Specification.class), any(Pageable.class));
    }

    @Test
    void rejectsInvalidPageAndSizeWithoutQueryingRepository() {
        var repository = mock(EnrollmentRepository.class);
        var service = new AdminEnrollmentQueryService(repository);

        assertThatThrownBy(() -> service.search(-1, 10, null, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.search(0, 101, null, null))
                .isInstanceOf(IllegalArgumentException.class);

        verifyNoInteractions(repository);
    }
}
