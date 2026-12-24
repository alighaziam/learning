package io.prouzal.app.learning;

import io.prouzal.catalog.api.dto.CourseResponse;
import io.prouzal.catalog.application.CourseCatalogService;
import io.prouzal.learning.application.port.PublishedLessonLookup;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

@RestController
@RequestMapping("/api/v1/me/learning/progress")
@PreAuthorize("isAuthenticated()")
public class LearnerProgressOverviewController {
    private final JdbcTemplate jdbc;
    private final CourseCatalogService catalog;
    private final PublishedLessonLookup publishedLessons;

    public LearnerProgressOverviewController(JdbcTemplate jdbc, CourseCatalogService catalog,
                                             PublishedLessonLookup publishedLessons) {
        this.jdbc = jdbc;
        this.catalog = catalog;
        this.publishedLessons = publishedLessons;
    }

    @GetMapping
    public ProgressPage getProgress(@RequestParam(required = false) String q,
                                    @RequestParam(defaultValue = "0") int page,
                                    @RequestParam(defaultValue = "10") int size,
                                    JwtAuthenticationToken authentication) {
        if (page < 0 || size < 1 || size > 50) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid page or size");
        }
        String subject = authentication == null ? null : authentication.getToken().getSubject();
        if (subject == null || subject.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
        String term = q == null ? "" : q.trim();
        if (term.length() > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Search term must not exceed 100 characters");
        }

        // Learning reads only its own persistence tables. Catalog and Content data are
        // obtained through their public application services/ports.
        List<EnrollmentRow> enrollments = jdbc.query(
                "SELECT ID, COURSE_ID, STATUS, UPDATED_AT FROM LEARNING_ENROLLMENTS "
                        + "WHERE LEARNER_SUBJECT=? AND STATUS<>'CANCELLED' "
                        + "ORDER BY UPDATED_AT DESC, COURSE_ID",
                (rs, row) -> new EnrollmentRow(rs.getString("ID"), rs.getString("COURSE_ID"),
                        rs.getString("STATUS"), rs.getTimestamp("UPDATED_AT").toInstant()),
                subject);

        List<CourseProgress> matching = new ArrayList<>();
        for (EnrollmentRow enrollment : enrollments) {
            CourseResponse course = catalog.get(enrollment.courseId());
            if (!term.isEmpty() && (course.title() == null
                    || !course.title().toLowerCase(java.util.Locale.ROOT)
                    .contains(term.toLowerCase(java.util.Locale.ROOT)))) {
                continue;
            }

            Set<String> publishedIds = publishedLessons.publishedLessonIds(enrollment.courseId());
            List<String> completedIds = jdbc.queryForList(
                    "SELECT LESSON_ID FROM LEARNING_LESSON_PROGRESS "
                            + "WHERE ENROLLMENT_ID=? AND COMPLETED=1",
                    String.class, enrollment.id());
            long completed = completedIds.stream().filter(publishedIds::contains).distinct().count();
            long total = publishedIds.size();
            Integer percentage = total == 0 ? null : (int) Math.round(completed * 100.0 / total);

            matching.add(new CourseProgress(enrollment.courseId(), course.title(), enrollment.status(),
                    total, completed, percentage, enrollment.lastActivity()));
        }

        matching.sort(Comparator.comparing(CourseProgress::lastActivity,
                Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(CourseProgress::courseId));
        long totalElements = matching.size();
        int fromIndex = (int) Math.min((long) page * size, totalElements);
        int toIndex = (int) Math.min((long) fromIndex + size, totalElements);
        List<CourseProgress> items = matching.subList(fromIndex, toIndex);
        return new ProgressPage(items, page, size, totalElements,
                (int) Math.ceil((double) totalElements / size));
    }

    private record EnrollmentRow(String id, String courseId, String status, Instant lastActivity) {}

    public record CourseProgress(String courseId, String courseTitle, String enrollmentStatus,
                                 long totalLessons, long completedLessons, Integer completionPercentage,
                                 Instant lastActivity) {}
    public record ProgressPage(List<CourseProgress> items, int page, int size,
                               long totalElements, int totalPages) {}
}
