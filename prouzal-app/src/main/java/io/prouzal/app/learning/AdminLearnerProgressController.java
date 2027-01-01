package io.prouzal.app.learning;

import io.prouzal.catalog.application.CourseCatalogService;
import io.prouzal.learning.application.AdminLearnerProgressQueryService;
import io.prouzal.users.application.AdminUserService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.data.domain.Page;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@RestController
@Validated
@PreAuthorize("hasRole('ADMIN')")
@RequestMapping("/api/v1/admin/users")
public class AdminLearnerProgressController {
    private final AdminUserService users;
    private final AdminLearnerProgressQueryService progress;
    private final CourseCatalogService courses;
    private final LearnerProgressReadAuditRecorder readAudit;
    private static final Logger log = LoggerFactory.getLogger(AdminLearnerProgressController.class);

    public AdminLearnerProgressController(AdminUserService users,
                                          AdminLearnerProgressQueryService progress,
                                          CourseCatalogService courses) {
        this(users, progress, courses, null);
    }

    @Autowired
    public AdminLearnerProgressController(AdminUserService users,
                                          AdminLearnerProgressQueryService progress,
                                          CourseCatalogService courses,
                                          LearnerProgressReadAuditRecorder readAudit) {
        this.users = users;
        this.progress = progress;
        this.courses = courses;
        this.readAudit = readAudit;
    }

    @GetMapping("/{id}/learning")
    public Page<LearnerCourse> learning(@PathVariable String id,
                                        @RequestParam(defaultValue = "0") @Min(0) int page,
                                        @RequestParam(defaultValue = "5") @Min(1) @Max(50) int size,
                                        Authentication authentication) {
        var user = users.get(id);
        var result = progress.findByLearnerSubject(user.externalSubject(), page, size);
        var courseIds = result.getContent().stream().map(AdminLearnerProgressQueryService.LearnerCourseProgress::courseId)
                .distinct().toList();
        Map<String, String> titles = courses.findSummariesByIds(courseIds, "").stream()
                .collect(Collectors.toMap(course -> course.id(), course -> course.title(), (left, right) -> left));
        Page<LearnerCourse> response = result.map(item -> new LearnerCourse(item.courseId(), titles.get(item.courseId()),
                item.status(), item.completedLessons(), item.updatedAt()));
        if (readAudit != null && authentication != null) {
            try {
                readAudit.record(authentication.getName(), "ADMIN_LEARNER_PROGRESS_VIEWED",
                        "LEARNER_PROGRESS", id, "page=" + page + ";size=" + size + ";total=" + result.getTotalElements());
            } catch (RuntimeException exception) {
                log.error("Unable to persist administrative learner progress audit event", exception);
            }
        }
        return response;
    }

    public record LearnerCourse(String courseId, String title, String status,
                                long completedLessons, Instant updatedAt) {}
}
