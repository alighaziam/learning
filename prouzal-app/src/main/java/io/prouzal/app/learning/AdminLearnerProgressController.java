package io.prouzal.app.learning;

import io.prouzal.catalog.infrastructure.persistence.repository.CourseRepository;
import io.prouzal.learning.infrastructure.persistence.repository.EnrollmentRepository;
import io.prouzal.learning.infrastructure.persistence.repository.LessonProgressRepository;
import io.prouzal.users.infrastructure.persistence.repository.UserRepository;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;

@RestController
@Validated
@PreAuthorize("hasRole('ADMIN')")
@RequestMapping("/api/v1/admin/users")
public class AdminLearnerProgressController {
    private final UserRepository users;
    private final EnrollmentRepository enrollments;
    private final LessonProgressRepository progress;
    private final CourseRepository courses;

    public AdminLearnerProgressController(UserRepository users, EnrollmentRepository enrollments,
                                          LessonProgressRepository progress, CourseRepository courses) {
        this.users = users;
        this.enrollments = enrollments;
        this.progress = progress;
        this.courses = courses;
    }

    @GetMapping("/{id}/learning")
    @Transactional(readOnly = true)
    public Page<LearnerCourse> learning(@PathVariable String id,
                                        @RequestParam(defaultValue = "0") @Min(0) int page,
                                        @RequestParam(defaultValue = "5") @Min(1) @Max(50) int size) {
        var user = users.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        return enrollments.findByLearnerSubject(user.getExternalSubject(), PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "updatedAt").and(Sort.by("id"))))
                .map(enrollment -> new LearnerCourse(enrollment.getCourseId(),
                        courses.findById(enrollment.getCourseId()).map(course -> course.getTitle()).orElse(null),
                        enrollment.getStatus().name(), progress.countByEnrollmentIdAndCompletedTrue(enrollment.getId()),
                        enrollment.getUpdatedAt()));
    }

    public record LearnerCourse(String courseId, String title, String status, long completedLessons, Instant updatedAt) {}
}
