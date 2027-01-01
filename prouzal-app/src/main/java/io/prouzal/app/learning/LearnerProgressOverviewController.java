package io.prouzal.app.learning;

import io.prouzal.catalog.api.dto.CourseResponse;
import io.prouzal.catalog.application.CourseCatalogService;
import io.prouzal.learning.application.port.PublishedLessonLookup;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/me/learning/progress")
@PreAuthorize("hasRole('LEARNER')")
public class LearnerProgressOverviewController {
    private static final int MAX_PAGE_SIZE = 50;
    private static final int MAX_SEARCH_LENGTH = 100;
    private static final int ORACLE_IN_LIMIT = 900;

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
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid page or size");
        }
        String subject = authentication == null ? null : authentication.getToken().getSubject();
        if (subject == null || subject.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
        String term = q == null ? "" : q.trim();
        if (term.length() > MAX_SEARCH_LENGTH) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Search term must not exceed 100 characters");
        }

        // Only learner-owned course references are passed to Catalog. No cross-context
        // tables are queried from this controller.
        List<String> matchingCourseIds = null;
        Map<String, String> courseTitles = new LinkedHashMap<>();
        if (!term.isEmpty()) {
            List<String> enrolledCourseIds = jdbc.queryForList(
                    "SELECT COURSE_ID FROM LEARNING_ENROLLMENTS "
                            + "WHERE LEARNER_SUBJECT=? AND STATUS<>'CANCELLED'",
                    String.class, subject);
            if (enrolledCourseIds.isEmpty()) {
                return emptyPage(page, size);
            }
            List<CourseResponse> matchingCourses = catalog.findSummariesByIds(enrolledCourseIds, term);
            if (matchingCourses.isEmpty()) {
                return emptyPage(page, size);
            }
            matchingCourseIds = matchingCourses.stream().map(CourseResponse::id).distinct().toList();
            matchingCourses.forEach(course -> courseTitles.put(course.id(), course.title()));
        }

        String courseFilter = matchingCourseIds == null ? ""
                : " AND (" + inPredicate("COURSE_ID", matchingCourseIds.size()) + ")";
        List<Object> filterArgs = new ArrayList<>();
        filterArgs.add(subject);
        if (matchingCourseIds != null) {
            filterArgs.addAll(matchingCourseIds);
        }

        Long count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM LEARNING_ENROLLMENTS "
                        + "WHERE LEARNER_SUBJECT=? AND STATUS<>'CANCELLED'" + courseFilter,
                Long.class, filterArgs.toArray());
        long totalElements = count == null ? 0 : count;
        if (totalElements == 0) {
            return emptyPage(page, size);
        }

        List<Object> pageArgs = new ArrayList<>(filterArgs);
        pageArgs.add((long) page * size);
        pageArgs.add(size);
        List<EnrollmentRow> enrollments = jdbc.query(
                "SELECT ID, COURSE_ID, STATUS, UPDATED_AT FROM LEARNING_ENROLLMENTS "
                        + "WHERE LEARNER_SUBJECT=? AND STATUS<>'CANCELLED'" + courseFilter
                        + " ORDER BY UPDATED_AT DESC, COURSE_ID ASC, ID ASC "
                        + "OFFSET ? ROWS FETCH NEXT ? ROWS ONLY",
                enrollmentMapper(), pageArgs.toArray());

        if (enrollments.isEmpty()) {
            return new ProgressPage(List.of(), page, size, totalElements, totalPages(totalElements, size));
        }

        Set<String> pageCourseIds = enrollments.stream().map(EnrollmentRow::courseId)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (matchingCourseIds == null) {
            catalog.findSummariesByIds(pageCourseIds, "")
                    .forEach(course -> courseTitles.put(course.id(), course.title()));
        }

        Set<String> enrollmentIds = enrollments.stream().map(EnrollmentRow::id)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Map<String, Set<String>> completedByEnrollment = new LinkedHashMap<>();
        enrollmentIds.forEach(id -> completedByEnrollment.put(id, new LinkedHashSet<>()));
        String progressSql = "SELECT ENROLLMENT_ID, LESSON_ID FROM LEARNING_LESSON_PROGRESS "
                + "WHERE COMPLETED=1 AND ENROLLMENT_ID IN (" + placeholders(enrollmentIds.size()) + ")";
        jdbc.query(progressSql, (rs, row) -> {
            completedByEnrollment.computeIfAbsent(rs.getString("ENROLLMENT_ID"), ignored -> new LinkedHashSet<>())
                    .add(rs.getString("LESSON_ID"));
            return null;
        }, enrollmentIds.toArray());

        Map<String, Set<String>> publishedByCourse = publishedLessons.publishedLessonIds(pageCourseIds);
        List<CourseProgress> items = new ArrayList<>(enrollments.size());
        for (EnrollmentRow enrollment : enrollments) {
            Set<String> publishedIds = publishedByCourse.getOrDefault(enrollment.courseId(), Set.of());
            long completed = completedByEnrollment.getOrDefault(enrollment.id(), Set.of()).stream()
                    .filter(publishedIds::contains).count();
            long total = publishedIds.size();
            Integer percentage = total == 0 ? null : (int) Math.round(completed * 100.0 / total);
            items.add(new CourseProgress(enrollment.courseId(),
                    courseTitles.getOrDefault(enrollment.courseId(), enrollment.courseId()),
                    enrollment.status(), total, completed, percentage, enrollment.lastActivity()));
        }

        return new ProgressPage(items, page, size, totalElements, totalPages(totalElements, size));
    }

    private String inPredicate(String column, int valueCount) {
        List<String> groups = new ArrayList<>();
        for (int remaining = valueCount; remaining > 0; remaining -= ORACLE_IN_LIMIT) {
            groups.add(column + " IN (" + placeholders(Math.min(remaining, ORACLE_IN_LIMIT)) + ")");
        }
        return String.join(" OR ", groups);
    }

    private ProgressPage emptyPage(int page, int size) {
        return new ProgressPage(List.of(), page, size, 0, 0);
    }

    private int totalPages(long totalElements, int size) {
        return (int) ((totalElements + size - 1) / size);
    }

    private String placeholders(int count) {
        return String.join(",", java.util.Collections.nCopies(count, "?"));
    }

    private RowMapper<EnrollmentRow> enrollmentMapper() {
        return (rs, row) -> {
            var updatedAt = rs.getTimestamp("UPDATED_AT");
            return new EnrollmentRow(rs.getString("ID"), rs.getString("COURSE_ID"),
                    rs.getString("STATUS"), updatedAt == null ? null : updatedAt.toInstant());
        };
    }

    private record EnrollmentRow(String id, String courseId, String status, Instant lastActivity) {}

    public record CourseProgress(String courseId, String courseTitle, String enrollmentStatus,
                                 long totalLessons, long completedLessons, Integer completionPercentage,
                                 Instant lastActivity) {}
    public record ProgressPage(List<CourseProgress> items, int page, int size,
                               long totalElements, int totalPages) {}
}
