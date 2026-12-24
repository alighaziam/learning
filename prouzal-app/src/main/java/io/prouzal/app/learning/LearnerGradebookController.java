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

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/api/v1/me/gradebook")
@PreAuthorize("isAuthenticated()")
public class LearnerGradebookController {
    private final JdbcTemplate jdbc;

    public LearnerGradebookController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping
    public GradebookPage getGradebook(@RequestParam(required = false) String q,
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
        String filter = term.isEmpty() ? "" : " AND LOWER(c.TITLE) LIKE LOWER(?) ESCAPE '\\'";
        Long total = term.isEmpty()
                ? jdbc.queryForObject("SELECT COUNT(*) FROM LEARNING_ENROLLMENTS e WHERE e.LEARNER_SUBJECT=? AND e.STATUS<>'CANCELLED'", Long.class, subject)
                : jdbc.queryForObject("SELECT COUNT(*) FROM LEARNING_ENROLLMENTS e LEFT JOIN CATALOG_COURSES c ON c.ID=e.COURSE_ID WHERE e.LEARNER_SUBJECT=? AND e.STATUS<>'CANCELLED'" + filter,
                        Long.class, subject, "%" + escapeLike(term) + "%");

        String sql = "WITH my_courses AS (" +
                " SELECT e.COURSE_ID,e.STATUS ENROLLMENT_STATUS,e.UPDATED_AT,c.TITLE" +
                " FROM LEARNING_ENROLLMENTS e LEFT JOIN CATALOG_COURSES c ON c.ID=e.COURSE_ID" +
                " WHERE e.LEARNER_SUBJECT=? AND e.STATUS<>'CANCELLED'" +
                "), homework_stats AS (" +
                " SELECT h.COURSE_ID,COUNT(s.ID) SUBMISSION_COUNT," +
                " COUNT(CASE WHEN s.SCORE IS NOT NULL AND s.MAX_SCORE IS NOT NULL THEN 1 END) GRADED_COUNT," +
                " NVL(SUM(CASE WHEN s.SCORE IS NOT NULL AND s.MAX_SCORE IS NOT NULL THEN s.SCORE ELSE 0 END),0) EARNED_SCORE," +
                " NVL(SUM(CASE WHEN s.SCORE IS NOT NULL AND s.MAX_SCORE IS NOT NULL THEN s.MAX_SCORE ELSE 0 END),0) MAX_SCORE," +
                " CASE WHEN SUM(CASE WHEN s.SCORE IS NOT NULL AND s.MAX_SCORE IS NOT NULL THEN s.MAX_SCORE ELSE 0 END)>0" +
                " THEN ROUND(SUM(CASE WHEN s.SCORE IS NOT NULL AND s.MAX_SCORE IS NOT NULL THEN s.SCORE ELSE 0 END)*100/" +
                " SUM(CASE WHEN s.SCORE IS NOT NULL AND s.MAX_SCORE IS NOT NULL THEN s.MAX_SCORE ELSE 0 END),2) END PERCENTAGE" +
                " FROM SCHOOL_HOMEWORK h LEFT JOIN SCHOOL_HOMEWORK_SUBMISSIONS s ON s.HOMEWORK_ID=h.ID AND s.LEARNER_SUBJECT=?" +
                " GROUP BY h.COURSE_ID" +
                "), ranked_attempts AS (" +
                " SELECT ass.COURSE_ID,a.ASSESSMENT_ID,a.EARNED_POINTS,a.TOTAL_POINTS," +
                " ROW_NUMBER() OVER (PARTITION BY a.ASSESSMENT_ID ORDER BY a.SCORE_PERCENT DESC,a.SUBMITTED_AT DESC,a.ID DESC) RN" +
                " FROM ASSESSMENT_ATTEMPTS a JOIN ASSESSMENTS ass ON ass.ID=a.ASSESSMENT_ID" +
                " WHERE a.LEARNER_SUBJECT=? AND a.STATUS='SUBMITTED'" +
                "), assessment_stats AS (" +
                " SELECT COURSE_ID,COUNT(*) ASSESSMENT_COUNT,SUM(EARNED_POINTS) EARNED_POINTS,SUM(TOTAL_POINTS) TOTAL_POINTS," +
                " CASE WHEN SUM(TOTAL_POINTS)>0 THEN ROUND(SUM(EARNED_POINTS)*100/SUM(TOTAL_POINTS),2) END PERCENTAGE" +
                " FROM ranked_attempts WHERE RN=1 GROUP BY COURSE_ID" +
                ") SELECT mc.COURSE_ID,mc.TITLE,mc.ENROLLMENT_STATUS,mc.UPDATED_AT," +
                " NVL(hs.SUBMISSION_COUNT,0) SUBMISSION_COUNT,NVL(hs.GRADED_COUNT,0) GRADED_COUNT," +
                " NVL(hs.EARNED_SCORE,0) EARNED_SCORE,NVL(hs.MAX_SCORE,0) MAX_SCORE,hs.PERCENTAGE," +
                " NVL(ast.ASSESSMENT_COUNT,0) ASSESSMENT_COUNT,NVL(ast.EARNED_POINTS,0) ASSESSMENT_EARNED_POINTS," +
                " NVL(ast.TOTAL_POINTS,0) ASSESSMENT_TOTAL_POINTS,ast.PERCENTAGE ASSESSMENT_PERCENTAGE" +
                " FROM my_courses mc LEFT JOIN homework_stats hs ON hs.COURSE_ID=mc.COURSE_ID" +
                " LEFT JOIN assessment_stats ast ON ast.COURSE_ID=mc.COURSE_ID" +
                (term.isEmpty() ? "" : " WHERE LOWER(mc.TITLE) LIKE LOWER(?) ESCAPE '\\'") +
                " ORDER BY mc.UPDATED_AT DESC,mc.COURSE_ID OFFSET ? ROWS FETCH NEXT ? ROWS ONLY";

        List<Object> parameters = new ArrayList<>();
        parameters.add(subject);
        parameters.add(subject);
        parameters.add(subject);
        if (!term.isEmpty()) parameters.add("%" + escapeLike(term) + "%");
        parameters.add((long) page * size);
        parameters.add(size);
        List<CourseGrade> items = jdbc.query(sql, (rs, row) -> new CourseGrade(
                rs.getString("COURSE_ID"), rs.getString("TITLE"), rs.getString("ENROLLMENT_STATUS"),
                rs.getLong("SUBMISSION_COUNT"), rs.getLong("GRADED_COUNT"),
                rs.getBigDecimal("EARNED_SCORE"), rs.getBigDecimal("MAX_SCORE"), rs.getBigDecimal("PERCENTAGE"),
                rs.getLong("ASSESSMENT_COUNT"), rs.getLong("ASSESSMENT_EARNED_POINTS"),
                rs.getLong("ASSESSMENT_TOTAL_POINTS"), rs.getBigDecimal("ASSESSMENT_PERCENTAGE"),
                rs.getTimestamp("UPDATED_AT").toInstant()), parameters.toArray());
        long totalElements = total == null ? 0 : total;
        int totalPages = (int) Math.ceil((double) totalElements / size);
        return new GradebookPage(items, page, size, totalElements, totalPages);
    }

    private String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    public record CourseGrade(String courseId, String courseTitle, String enrollmentStatus,
                              long homeworkSubmissionCount, long homeworkGradedCount,
                              BigDecimal homeworkEarnedScore, BigDecimal homeworkMaxScore,
                              BigDecimal homeworkPercentage, long assessmentCount,
                              long assessmentEarnedPoints, long assessmentTotalPoints,
                              BigDecimal assessmentPercentage, Instant updatedAt) {}

    public record GradebookPage(List<CourseGrade> items, int page, int size,
                                long totalElements, int totalPages) {}
}
