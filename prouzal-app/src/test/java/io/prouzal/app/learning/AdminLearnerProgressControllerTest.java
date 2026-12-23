package io.prouzal.app.learning;

import io.prouzal.catalog.infrastructure.persistence.repository.CourseRepository;
import io.prouzal.learning.infrastructure.persistence.entity.EnrollmentEntity;
import io.prouzal.learning.infrastructure.persistence.repository.EnrollmentRepository;
import io.prouzal.learning.infrastructure.persistence.repository.LessonProgressRepository;
import io.prouzal.users.infrastructure.persistence.entity.UserEntity;
import io.prouzal.users.infrastructure.persistence.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AdminLearnerProgressControllerTest {
    private final UserRepository users = mock(UserRepository.class);
    private final EnrollmentRepository enrollments = mock(EnrollmentRepository.class);
    private final LessonProgressRepository progress = mock(LessonProgressRepository.class);
    private final CourseRepository courses = mock(CourseRepository.class);
    private final AdminLearnerProgressController controller = new AdminLearnerProgressController(users, enrollments, progress, courses);

    @Test
    void returnsOnlyTheSelectedUsersCoursesAndCompletedLessonCount() {
        var user = new UserEntity("subject-1", "demo@example.invalid", "Demo", Instant.now());
        var enrollment = new EnrollmentEntity("subject-1", "course-1", Instant.now());
        when(users.findById(user.getId())).thenReturn(Optional.of(user));
        when(enrollments.findByLearnerSubject(eq("subject-1"), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(enrollment)));
        when(progress.countByEnrollmentIdAndCompletedTrue(enrollment.getId())).thenReturn(3L);

        var result = controller.learning(user.getId(), 0, 5);

        assertEquals(1, result.getTotalElements());
        assertEquals("course-1", result.getContent().getFirst().courseId());
        assertEquals(3, result.getContent().getFirst().completedLessons());
        verify(enrollments).findByLearnerSubject(eq("subject-1"), any(Pageable.class));
    }

    @Test
    void rejectsUnknownUsers() {
        assertThrows(ResponseStatusException.class, () -> controller.learning("unknown", 0, 5));
        verifyNoInteractions(enrollments, progress, courses);
    }
}
