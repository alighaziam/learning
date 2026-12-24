package io.prouzal.app.learning;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/api/v1/me/learning/progress")
@PreAuthorize("isAuthenticated()")
public class LearnerProgressOverviewController {
    private final JdbcTemplate jdbc;

    public LearnerProgressOverviewController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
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
        String filter = term.isEmpty() ? "" : " AND LOWER(c.TITLE) LIKE LOWER(?)";
        String countSql = "SELECT COUNT(*) FROM LEARNING_ENROLLMENTS e LEFT JOIN CATALOG_COURSES c ON c.ID=e.COURSE_ID "
                + "WHERE e.LEARNER_SUBJECT=? AND e.STATUS<>'CANCELLED'" + filter;
        Long total = term.isEmpty()
                ? jdbc.queryForObject(countSql, Long.class, subject)
                : jdbc.queryForObject(countSql, Long.class, subject, "%" + term + "%");

        String sql = "SELECT e.COURSE_ID,c.TITLE,e.STATUS,"
                + "COUNT(DISTINCT CASE WHEN l.STATUS='PUBLISHED' THEN l.ID END) TOTAL_LESSONS,"
                + "COUNT(DISTINCT CASE WHEN l.STATUS='PUBLISHED' AND p.COMPLETED=1 THEN l.ID END) COMPLETED_LESSONS,"
                + "e.UPDATED_AT LAST_ACTIVITY "
                + "FROM LEARNING_ENROLLMENTS e "
                + "LEFT JOIN CATALOG_COURSES c ON c.ID=e.COURSE_ID "
                + "LEFT JOIN CONTENT_LESSONS l ON l.COURSE_ID=e.COURSE_ID AND l.STATUS='PUBLISHED' "
                + "LEFT JOIN LEARNING_LESSON_PROGRESS p ON p.ENROLLMENT_ID=e.ID AND p.LESSON_ID=l.ID "
                + "WHERE e.LEARNER_SUBJECT=? AND e.STATUS<>'CANCELLED'" + filter + " "
                + "GROUP BY e.COURSE_ID,c.TITLE,e.STATUS,e.UPDATED_AT "
                + "ORDER BY e.UPDATED_AT DESC,e.COURSE_ID OFFSET ? ROWS FETCH NEXT ? ROWS ONLY";
        List<Object> parameters = new ArrayList<>();
        parameters.add(subject);
        if (!term.isEmpty()) parameters.add("%" + term + "%");
        parameters.add((long) page * size);
        parameters.add(size);
        List<CourseProgress> items = jdbc.query(sql, (rs, row) -> {
            long totalLessons = rs.getLong("TOTAL_LESSONS");
            long completedLessons = rs.getLong("COMPLETED_LESSONS");
            Integer percentage = totalLessons == 0 ? null : (int) Math.round(completedLessons * 100.0 / totalLessons);
            return new CourseProgress(rs.getString("COURSE_ID"), rs.getString("TITLE"),
                    rs.getString("STATUS"), totalLessons, completedLessons, percentage,
                    rs.getTimestamp("LAST_ACTIVITY").toInstant());
        }, parameters.toArray());
        long totalElements = total == null ? 0 : total;
        return new ProgressPage(items, page, size, totalElements,
                (int) Math.ceil((double) totalElements / size));
    }

    public record CourseProgress(String courseId, String courseTitle, String enrollmentStatus,
                                 long totalLessons, long completedLessons, Integer completionPercentage,
                                 Instant lastActivity) {}
    public record ProgressPage(List<CourseProgress> items, int page, int size,
                               long totalElements, int totalPages) {}
}
