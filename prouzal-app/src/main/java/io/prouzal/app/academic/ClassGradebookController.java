package io.prouzal.app.academic;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/teacher/classes/{classId}/gradebook")
@PreAuthorize("hasRole('TEACHER')")
public class ClassGradebookController {
    private final JdbcTemplate jdbc;

    public ClassGradebookController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping
    public GradebookPage getGradebook(@PathVariable String classId,
                                      @RequestParam(required = false) String q,
                                      @RequestParam(defaultValue = "0") int page,
                                      @RequestParam(defaultValue = "20") int size,
                                      JwtAuthenticationToken authentication) {
        validateId(classId);
        if (page < 0 || size < 1 || size > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid page or size");
        }
        String teacher = authentication == null ? null : authentication.getToken().getSubject();
        if (teacher == null || teacher.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
        Integer authorized = jdbc.queryForObject(
                "SELECT COUNT(*) FROM SCHOOL_CLASSROOM_MEMBERS WHERE CLASSROOM_ID=? AND USER_SUBJECT=? AND MEMBER_ROLE='TEACHER'",
                Integer.class, classId, teacher);
        if (authorized == null || authorized == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }

        String term = q == null ? "" : q.trim();
        String searchClause = term.isEmpty() ? "" : " AND (LOWER(NVL(u.DISPLAY_NAME,lm.USER_SUBJECT)) LIKE LOWER(?) OR LOWER(NVL(u.EMAIL,' ')) LIKE LOWER(?) OR LOWER(lm.USER_SUBJECT) LIKE LOWER(?))";
        String rosterCountSql = "SELECT COUNT(*) FROM SCHOOL_CLASSROOM_MEMBERS lm LEFT JOIN APP_USERS u ON u.EXTERNAL_SUBJECT=lm.USER_SUBJECT WHERE lm.CLASSROOM_ID=? AND lm.MEMBER_ROLE='LEARNER'";
        Long total = term.isEmpty()
                ? jdbc.queryForObject(rosterCountSql, Long.class, classId)
                : jdbc.queryForObject(rosterCountSql + searchClause, Long.class, classId,
                    "%" + term + "%", "%" + term + "%", "%" + term + "%");

        String sql = "WITH homework_stats AS (" +
                " SELECT s.LEARNER_SUBJECT,COUNT(DISTINCT s.ID) SUBMISSION_COUNT," +
                " COUNT(DISTINCT CASE WHEN s.SCORE IS NOT NULL AND s.MAX_SCORE IS NOT NULL THEN s.ID END) GRADED_COUNT," +
                " NVL(SUM(s.SCORE),0) EARNED_SCORE,NVL(SUM(s.MAX_SCORE),0) MAX_SCORE," +
                " CASE WHEN SUM(s.MAX_SCORE)>0 THEN ROUND(SUM(s.SCORE)*100/SUM(s.MAX_SCORE),2) ELSE NULL END PERCENTAGE" +
                " FROM SCHOOL_CLASSROOM_COURSES cc JOIN SCHOOL_HOMEWORK h ON h.COURSE_ID=cc.COURSE_ID" +
                " JOIN SCHOOL_HOMEWORK_SUBMISSIONS s ON s.HOMEWORK_ID=h.ID" +
                " WHERE cc.CLASSROOM_ID=? GROUP BY s.LEARNER_SUBJECT" +
                "), ranked_attempts AS (" +
                " SELECT a.LEARNER_SUBJECT,a.ASSESSMENT_ID,a.EARNED_POINTS,a.TOTAL_POINTS," +
                " ROW_NUMBER() OVER (PARTITION BY a.LEARNER_SUBJECT,a.ASSESSMENT_ID" +
                " ORDER BY a.SCORE_PERCENT DESC,a.SUBMITTED_AT DESC,a.ID DESC) RN" +
                " FROM ASSESSMENT_ATTEMPTS a JOIN ASSESSMENTS ass ON ass.ID=a.ASSESSMENT_ID" +
                " WHERE a.STATUS='SUBMITTED' AND ass.COURSE_ID IN" +
                " (SELECT COURSE_ID FROM SCHOOL_CLASSROOM_COURSES WHERE CLASSROOM_ID=?)" +
                "), assessment_stats AS (" +
                " SELECT LEARNER_SUBJECT,COUNT(*) ASSESSMENT_COUNT,SUM(EARNED_POINTS) ASSESSMENT_EARNED_POINTS," +
                " SUM(TOTAL_POINTS) ASSESSMENT_TOTAL_POINTS," +
                " CASE WHEN SUM(TOTAL_POINTS)>0 THEN ROUND(SUM(EARNED_POINTS)*100/SUM(TOTAL_POINTS),2) ELSE NULL END ASSESSMENT_PERCENTAGE" +
                " FROM ranked_attempts WHERE RN=1 GROUP BY LEARNER_SUBJECT" +
                ") SELECT lm.USER_SUBJECT," +
                " NVL(hs.SUBMISSION_COUNT,0) SUBMISSION_COUNT,NVL(hs.GRADED_COUNT,0) GRADED_COUNT," +
                " NVL(hs.EARNED_SCORE,0) EARNED_SCORE,NVL(hs.MAX_SCORE,0) MAX_SCORE,hs.PERCENTAGE," +
                " NVL(ast.ASSESSMENT_COUNT,0) ASSESSMENT_COUNT,NVL(ast.ASSESSMENT_EARNED_POINTS,0) ASSESSMENT_EARNED_POINTS," +
                " NVL(ast.ASSESSMENT_TOTAL_POINTS,0) ASSESSMENT_TOTAL_POINTS,ast.ASSESSMENT_PERCENTAGE," +
                " NVL(u.DISPLAY_NAME,lm.USER_SUBJECT) DISPLAY_NAME,u.EMAIL EMAIL" +
                " FROM SCHOOL_CLASSROOM_MEMBERS lm" +
                " LEFT JOIN APP_USERS u ON u.EXTERNAL_SUBJECT=lm.USER_SUBJECT" +
                " LEFT JOIN homework_stats hs ON hs.LEARNER_SUBJECT=lm.USER_SUBJECT" +
                " LEFT JOIN assessment_stats ast ON ast.LEARNER_SUBJECT=lm.USER_SUBJECT" +
                " WHERE lm.CLASSROOM_ID=? AND lm.MEMBER_ROLE='LEARNER'" + searchClause +
                " ORDER BY NVL(u.DISPLAY_NAME,lm.USER_SUBJECT),lm.USER_SUBJECT OFFSET ? ROWS FETCH NEXT ? ROWS ONLY";
        List<Object> parameters = new java.util.ArrayList<>();
        parameters.add(classId);
        parameters.add(classId);
        parameters.add(classId);
        if (!term.isEmpty()) {
            parameters.add("%" + term + "%");
            parameters.add("%" + term + "%");
            parameters.add("%" + term + "%");
        }
        parameters.add((long) page * size);
        parameters.add(size);
        List<GradebookRow> rows = jdbc.query(sql, (rs, row) -> new GradebookRow(
                rs.getString("USER_SUBJECT"), rs.getString("DISPLAY_NAME"), rs.getString("EMAIL"), rs.getLong("SUBMISSION_COUNT"),
                rs.getLong("GRADED_COUNT"), rs.getBigDecimal("EARNED_SCORE"),
                rs.getBigDecimal("MAX_SCORE"), rs.getBigDecimal("PERCENTAGE"),
                rs.getLong("ASSESSMENT_COUNT"), rs.getLong("ASSESSMENT_EARNED_POINTS"),
                rs.getLong("ASSESSMENT_TOTAL_POINTS"), rs.getBigDecimal("ASSESSMENT_PERCENTAGE")), parameters.toArray());
        return new GradebookPage(rows, page, size, total == null ? 0 : total);
    }

    private void validateId(String value) {
        try {
            UUID.fromString(value);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
    }

    public record GradebookRow(String learnerSubject, String learnerName, String email, long submissionCount, long gradedCount,
                               BigDecimal earnedScore, BigDecimal maxScore, BigDecimal percentage,
                               long assessmentCount, long assessmentEarnedPoints, long assessmentTotalPoints,
                               BigDecimal assessmentPercentage) {}
    public record GradebookPage(List<GradebookRow> items, int page, int size, long totalElements) {}
}
