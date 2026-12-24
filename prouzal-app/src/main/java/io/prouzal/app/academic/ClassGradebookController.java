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
        String searchClause = term.isEmpty() ? "" : " AND LOWER(lm.USER_SUBJECT) LIKE LOWER(?)";
        Long total = term.isEmpty()
                ? jdbc.queryForObject("SELECT COUNT(*) FROM SCHOOL_CLASSROOM_MEMBERS lm WHERE lm.CLASSROOM_ID=? AND lm.MEMBER_ROLE='LEARNER'", Long.class, classId)
                : jdbc.queryForObject("SELECT COUNT(*) FROM SCHOOL_CLASSROOM_MEMBERS lm WHERE lm.CLASSROOM_ID=? AND lm.MEMBER_ROLE='LEARNER'" + searchClause, Long.class, classId, "%" + term + "%");

        String sql = "SELECT lm.USER_SUBJECT," +
                "COUNT(DISTINCT s.ID) SUBMISSION_COUNT," +
                "COUNT(DISTINCT CASE WHEN s.SCORE IS NOT NULL AND s.MAX_SCORE IS NOT NULL THEN s.ID END) GRADED_COUNT," +
                "NVL(SUM(s.SCORE),0) EARNED_SCORE,NVL(SUM(s.MAX_SCORE),0) MAX_SCORE," +
                "CASE WHEN SUM(s.MAX_SCORE) > 0 THEN ROUND(SUM(s.SCORE)*100/SUM(s.MAX_SCORE),2) ELSE NULL END PERCENTAGE " +
                "FROM SCHOOL_CLASSROOM_MEMBERS lm " +
                "LEFT JOIN SCHOOL_CLASSROOM_COURSES cc ON cc.CLASSROOM_ID=lm.CLASSROOM_ID " +
                "LEFT JOIN SCHOOL_HOMEWORK h ON h.COURSE_ID=cc.COURSE_ID " +
                "LEFT JOIN SCHOOL_HOMEWORK_SUBMISSIONS s ON s.HOMEWORK_ID=h.ID AND s.LEARNER_SUBJECT=lm.USER_SUBJECT " +
                "WHERE lm.CLASSROOM_ID=? AND lm.MEMBER_ROLE='LEARNER'" + searchClause +
                " GROUP BY lm.USER_SUBJECT ORDER BY lm.USER_SUBJECT " +
                "OFFSET ? ROWS FETCH NEXT ? ROWS ONLY";
        List<Object> parameters = new java.util.ArrayList<>();
        parameters.add(classId);
        if (!term.isEmpty()) parameters.add("%" + term + "%");
        parameters.add((long) page * size);
        parameters.add(size);
        List<GradebookRow> rows = jdbc.query(sql, (rs, row) -> new GradebookRow(
                rs.getString("USER_SUBJECT"), rs.getLong("SUBMISSION_COUNT"),
                rs.getLong("GRADED_COUNT"), rs.getBigDecimal("EARNED_SCORE"),
                rs.getBigDecimal("MAX_SCORE"), rs.getBigDecimal("PERCENTAGE")), parameters.toArray());
        return new GradebookPage(rows, page, size, total == null ? 0 : total);
    }

    private void validateId(String value) {
        try {
            UUID.fromString(value);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
    }

    public record GradebookRow(String learnerSubject, long submissionCount, long gradedCount,
                               BigDecimal earnedScore, BigDecimal maxScore, BigDecimal percentage) {}
    public record GradebookPage(List<GradebookRow> items, int page, int size, long totalElements) {}
}
