package io.prouzal.learning.application;

import io.prouzal.learning.infrastructure.persistence.entity.EnrollmentEntity;
import io.prouzal.learning.infrastructure.persistence.repository.EnrollmentRepository;
import io.prouzal.learning.infrastructure.persistence.repository.LessonProgressRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AdminLearnerProgressQueryServiceTest {
    private final EnrollmentRepository enrollments = mock(EnrollmentRepository.class);
    private final LessonProgressRepository progress = mock(LessonProgressRepository.class);
    private final AdminLearnerProgressQueryService service =
            new AdminLearnerProgressQueryService(enrollments, progress);

    @Test
    void returnsProgressOnlyForTheRequestedLearner() {
        var enrollment = new EnrollmentEntity("learner-1", "course-1", Instant.parse("2026-12-25T10:00:00Z"));
        when(enrollments.findByLearnerSubject(eq("learner-1"), any()))
                .thenReturn(new PageImpl<>(List.of(enrollment), PageRequest.of(0, 5), 1));
        when(progress.countByEnrollmentIdAndCompletedTrue(enrollment.getId())).thenReturn(3L);

        var result = service.findByLearnerSubject("learner-1", 0, 5);

        assertThat(result.getTotalElements()).isEqualTo(1);
        assertThat(result.getContent().getFirst().courseId()).isEqualTo("course-1");
        assertThat(result.getContent().getFirst().completedLessons()).isEqualTo(3);
        verify(enrollments).findByLearnerSubject(eq("learner-1"), any());
        verify(progress).countByEnrollmentIdAndCompletedTrue(enrollment.getId());
    }

    @Test
    void rejectsMissingLearnerAndInvalidPagination() {
        assertThatThrownBy(() -> service.findByLearnerSubject(" ", 0, 5))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.findByLearnerSubject("learner-1", 0, 51))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(enrollments, progress);
    }
}
