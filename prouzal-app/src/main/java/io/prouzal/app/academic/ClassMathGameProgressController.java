package io.prouzal.app.academic;

import org.springframework.http.HttpStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import io.prouzal.app.learning.LearnerProgressReadAuditRecorder;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/teacher/classes/{classId}/math-game-progress")
@PreAuthorize("hasRole('TEACHER')")
public class ClassMathGameProgressController {
    private final JdbcTemplate jdbc;
    private final LearnerProgressReadAuditRecorder readAudit;
    private static final Logger log = LoggerFactory.getLogger(ClassMathGameProgressController.class);

    public ClassMathGameProgressController(JdbcTemplate jdbc) {
        this(jdbc, null);
    }

    @Autowired
    public ClassMathGameProgressController(JdbcTemplate jdbc, LearnerProgressReadAuditRecorder readAudit) {
        this.jdbc = jdbc;
        this.readAudit = readAudit;
    }

    @GetMapping
    public ProgressPage getProgress(@PathVariable String classId,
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
        if (term.length() > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Search term must not exceed 100 characters");
        }
        String search = term.isEmpty() ? "" :
                " AND (LOWER(NVL(u.DISPLAY_NAME,lm.USER_SUBJECT)) LIKE LOWER(?)" +
                " OR LOWER(NVL(u.EMAIL,' ')) LIKE LOWER(?) OR LOWER(lm.USER_SUBJECT) LIKE LOWER(?))";
        List<Object> args = new ArrayList<>();
        args.add(classId);
        if (!term.isEmpty()) {
            String pattern = "%" + term + "%";
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
        }
        Long total = jdbc.queryForObject(
                "SELECT COUNT(*) FROM SCHOOL_CLASSROOM_MEMBERS lm" +
                " LEFT JOIN APP_USERS u ON u.EXTERNAL_SUBJECT=lm.USER_SUBJECT" +
                " WHERE lm.CLASSROOM_ID=? AND lm.MEMBER_ROLE='LEARNER'" + search,
                Long.class, args.toArray());

        String sql = "WITH game_stats AS (" +
                " SELECT s.LEARNER_SUBJECT,COUNT(*) SESSION_COUNT,ROUND(AVG(s.SCORE),2) AVERAGE_SCORE," +
                " MAX(s.SCORE) BEST_SCORE,SUM(s.DURATION_SECONDS) TOTAL_DURATION_SECONDS," +
                " MAX(s.COMPLETED_AT) LAST_PLAYED_AT" +
                " FROM LEARNING_MATH_GAME_SESSIONS s" +
                " JOIN SCHOOL_CLASSROOM_MEMBERS enrolled ON enrolled.USER_SUBJECT=s.LEARNER_SUBJECT" +
                " AND enrolled.CLASSROOM_ID=? AND enrolled.MEMBER_ROLE='LEARNER'" +
                " GROUP BY s.LEARNER_SUBJECT" +
                ") SELECT lm.USER_SUBJECT,NVL(u.DISPLAY_NAME,lm.USER_SUBJECT) LEARNER_NAME,u.EMAIL EMAIL," +
                " NVL(gs.SESSION_COUNT,0) SESSION_COUNT,NVL(gs.AVERAGE_SCORE,0) AVERAGE_SCORE," +
                " NVL(gs.BEST_SCORE,0) BEST_SCORE,NVL(gs.TOTAL_DURATION_SECONDS,0) TOTAL_DURATION_SECONDS," +
                " gs.LAST_PLAYED_AT" +
                " FROM SCHOOL_CLASSROOM_MEMBERS lm" +
                " LEFT JOIN APP_USERS u ON u.EXTERNAL_SUBJECT=lm.USER_SUBJECT" +
                " LEFT JOIN game_stats gs ON gs.LEARNER_SUBJECT=lm.USER_SUBJECT" +
                " WHERE lm.CLASSROOM_ID=? AND lm.MEMBER_ROLE='LEARNER'" + search +
                " ORDER BY gs.LAST_PLAYED_AT DESC NULLS LAST,NVL(u.DISPLAY_NAME,lm.USER_SUBJECT),lm.USER_SUBJECT" +
                " OFFSET ? ROWS FETCH NEXT ? ROWS ONLY";
        List<Object> parameters = new ArrayList<>();
        parameters.add(classId);
        parameters.add(classId);
        if (!term.isEmpty()) {
            String pattern = "%" + term + "%";
            parameters.add(pattern);
            parameters.add(pattern);
            parameters.add(pattern);
        }
        parameters.add((long) page * size);
        parameters.add(size);
        List<ProgressRow> items = jdbc.query(sql, (rs, row) -> {
            var lastPlayed = rs.getTimestamp("LAST_PLAYED_AT");
            return new ProgressRow(rs.getString("USER_SUBJECT"), rs.getString("LEARNER_NAME"),
                    rs.getString("EMAIL"), rs.getLong("SESSION_COUNT"),
                    rs.getBigDecimal("AVERAGE_SCORE"), rs.getInt("BEST_SCORE"),
                    rs.getLong("TOTAL_DURATION_SECONDS"),
                    lastPlayed == null ? null : lastPlayed.toInstant());
        }, parameters.toArray());
        ProgressPage result = new ProgressPage(items, page, size, total == null ? 0 : total);
        if (readAudit != null) {
            try {
                readAudit.record(teacher, "TEACHER_CLASS_MATH_PROGRESS_VIEWED",
                        "CLASSROOM_LEARNER_PROGRESS", classId,
                        "page=" + page + ";size=" + size + ";total=" + result.totalElements());
            } catch (RuntimeException exception) {
                log.error("Unable to persist teacher class progress audit event", exception);
            }
        }
        return result;
    }

    private void validateId(String value) {
        try {
            UUID.fromString(value);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
    }

    public record ProgressRow(String learnerSubject, String learnerName, String email,
                              long sessionCount, BigDecimal averageScore, int bestScore,
                              long totalDurationSeconds, Instant lastPlayedAt) {}
    public record ProgressPage(List<ProgressRow> items, int page, int size, long totalElements) {}
}
