package io.prouzal.app.analytics;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@PreAuthorize("hasRole('ADMIN')")
@RequestMapping("/api/v1/admin/analytics")
public class AdminTeacherOperationalAnalyticsController {
    private static final Duration MAX_RANGE = Duration.ofDays(366);
    private final JdbcTemplate jdbc;

    public AdminTeacherOperationalAnalyticsController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/teacher-operations")
    public List<TeacherOperationalSummary> teacherOperations(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
        validateRange(from, to);
        Map<String, Metrics> metrics = new LinkedHashMap<>();

        for (String subject : jdbc.queryForList(
                "SELECT DISTINCT USER_SUBJECT FROM SCHOOL_CLASSROOM_MEMBERS WHERE MEMBER_ROLE='TEACHER' ORDER BY USER_SUBJECT",
                String.class)) {
            metrics.put(subject, new Metrics(subject));
        }

        // This is the current recurring timetable snapshot, not a historical schedule for the selected period.
        for (Map<String, Object> row : jdbc.queryForList("""
                SELECT TEACHER_SUBJECT, COUNT(*) WEEKLY_SLOT_COUNT,
                       SUM(END_MINUTE-START_MINUTE) WEEKLY_MINUTES
                  FROM SCHOOL_CLASS_SCHEDULES
                 GROUP BY TEACHER_SUBJECT
                """)) {
            Metrics value = metrics.computeIfAbsent(string(row, "TEACHER_SUBJECT"), Metrics::new);
            value.weeklyScheduledSlots = number(row, "WEEKLY_SLOT_COUNT");
            value.weeklyScheduledMinutes = number(row, "WEEKLY_MINUTES");
        }

        // Only a teacher participant row proves a recorded connection; session creator is deliberately not used.
        for (Map<String, Object> row : jdbc.queryForList("""
                SELECT p.USER_SUBJECT TEACHER_SUBJECT,
                       COUNT(DISTINCT s.ID) ONLINE_SESSIONS_ATTENDED,
                       SUM(p.DURATION_SECONDS) ONLINE_CONNECTED_SECONDS
                  FROM SCHOOL_ONLINE_SESSIONS s
                  JOIN SCHOOL_ONLINE_PARTICIPANTS p ON p.SESSION_ID=s.ID
                 WHERE s.STATUS='ENDED' AND p.MEMBER_ROLE='TEACHER'
                   AND s.STARTS_AT >= ? AND s.STARTS_AT < ?
                 GROUP BY p.USER_SUBJECT
                """, Timestamp.from(from), Timestamp.from(to))) {
            Metrics value = metrics.computeIfAbsent(string(row, "TEACHER_SUBJECT"), Metrics::new);
            value.onlineSessionsAttended = number(row, "ONLINE_SESSIONS_ATTENDED");
            value.onlineConnectedSeconds = number(row, "ONLINE_CONNECTED_SECONDS");
        }

        return metrics.values().stream()
                .sorted(java.util.Comparator.comparing(value -> value.teacherSubject))
                .map(value -> new TeacherOperationalSummary(value.teacherSubject,
                        value.weeklyScheduledSlots, value.weeklyScheduledMinutes,
                        value.onlineSessionsAttended,
                        BigDecimal.valueOf(value.onlineConnectedSeconds)
                                .divide(BigDecimal.valueOf(60), 2, RoundingMode.HALF_UP)))
                .toList();
    }

    private static void validateRange(Instant from, Instant to) {
        Instant now = Instant.now();
        if (from == null || to == null || !from.isBefore(to) || to.isAfter(now.plusSeconds(60))
                || Duration.between(from, to).compareTo(MAX_RANGE) > 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Date range must be valid, not in the future, and no longer than 366 days");
        }
    }

    private static String string(Map<String, Object> row, String key) {
        Object value = row.get(key);
        return value == null ? "" : value.toString();
    }

    private static long number(Map<String, Object> row, String key) {
        Object value = row.get(key);
        return value instanceof Number number ? number.longValue() : 0L;
    }

    private static final class Metrics {
        final String teacherSubject;
        long weeklyScheduledSlots;
        long weeklyScheduledMinutes;
        long onlineSessionsAttended;
        long onlineConnectedSeconds;

        private Metrics(String teacherSubject) {
            this.teacherSubject = teacherSubject;
        }
    }

    public record TeacherOperationalSummary(String teacherSubject, long weeklyScheduledSlots,
            long weeklyScheduledMinutes, long onlineSessionsAttended, BigDecimal onlineConnectedMinutes) { }
}
