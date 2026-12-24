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
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@PreAuthorize("hasRole('ADMIN')")
@RequestMapping("/api/v1/admin/analytics")
public class AdminClassroomOperationalAnalyticsController {
    private static final Duration MAX_RANGE = Duration.ofDays(366);
    private final JdbcTemplate jdbc;

    public AdminClassroomOperationalAnalyticsController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/classroom-operations")
    public List<ClassroomOperationalSummary> classroomOperations(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
        validateRange(from, to);
        Map<String, Metrics> metrics = new LinkedHashMap<>();
        List<Map<String, Object>> classrooms = jdbc.queryForList("""
                SELECT c.ID CLASSROOM_ID, c.TITLE CLASSROOM_TITLE,
                       ay.TITLE ACADEMIC_YEAR_TITLE, c.GRADE_CODE
                  FROM SCHOOL_CLASSROOMS c
                  JOIN SCHOOL_ACADEMIC_YEARS ay ON ay.ID=c.ACADEMIC_YEAR_ID
                 ORDER BY ay.STARTS_ON DESC, c.TITLE, c.ID
                """);
        for (Map<String, Object> row : classrooms) {
            String id = string(row, "CLASSROOM_ID");
            Metrics value = new Metrics();
            value.classroomId = id;
            value.classroomTitle = string(row, "CLASSROOM_TITLE");
            value.academicYearTitle = string(row, "ACADEMIC_YEAR_TITLE");
            value.gradeCode = string(row, "GRADE_CODE");
            metrics.put(id, value);
        }

        List<Map<String, Object>> manualRows = jdbc.queryForList("""
                SELECT s.CLASSROOM_ID,
                       COUNT(DISTINCT s.ID) SESSION_COUNT,
                       COUNT(r.ID) MARKED_COUNT,
                       COUNT(CASE WHEN r.STATUS='PRESENT' THEN 1 END) PRESENT_COUNT,
                       COUNT(CASE WHEN r.STATUS='ABSENT' THEN 1 END) ABSENT_COUNT,
                       COUNT(CASE WHEN r.STATUS='LATE' THEN 1 END) LATE_COUNT,
                       COUNT(CASE WHEN r.STATUS='EXCUSED' THEN 1 END) EXCUSED_COUNT
                  FROM SCHOOL_ATTENDANCE_SESSIONS s
                  LEFT JOIN SCHOOL_ATTENDANCE_RECORDS r
                    ON r.SESSION_ID=s.ID AND r.MARKED_BY NOT LIKE 'ONLINE:%'
                 WHERE s.ONLINE_SESSION_ID IS NULL
                   AND s.ATTENDANCE_DATE >= ? AND s.ATTENDANCE_DATE < ?
                 GROUP BY s.CLASSROOM_ID
                """, Timestamp.from(from), Timestamp.from(to));
        for (Map<String, Object> row : manualRows) {
            Metrics value = metrics.get(string(row, "CLASSROOM_ID"));
            if (value == null) continue;
            value.manualSessions = number(row, "SESSION_COUNT");
            value.manualMarkedRecords = number(row, "MARKED_COUNT");
            value.presentRecords = number(row, "PRESENT_COUNT");
            value.absentRecords = number(row, "ABSENT_COUNT");
            value.lateRecords = number(row, "LATE_COUNT");
            value.excusedRecords = number(row, "EXCUSED_COUNT");
        }

        List<Map<String, Object>> onlineRows = jdbc.queryForList("""
                SELECT s.CLASSROOM_ID,
                       COUNT(DISTINCT s.ID) SESSION_COUNT,
                       COUNT(p.ID) PARTICIPANT_COUNT,
                       COUNT(CASE WHEN p.ID IS NOT NULL AND p.DURATION_SECONDS >=
                           CEIL((CAST(s.ENDS_AT AS DATE)-CAST(s.STARTS_AT AS DATE))*86400*0.5)
                           THEN 1 END) HALF_DURATION_COUNT,
                       AVG(CASE WHEN p.ID IS NOT NULL THEN LEAST(100,
                           p.DURATION_SECONDS / NULLIF((CAST(s.ENDS_AT AS DATE)-CAST(s.STARTS_AT AS DATE))*86400,0)*100)
                           END) AVG_PARTICIPATION_PERCENT
                  FROM SCHOOL_ONLINE_SESSIONS s
                  LEFT JOIN SCHOOL_ONLINE_PARTICIPANTS p
                    ON p.SESSION_ID=s.ID AND p.MEMBER_ROLE='LEARNER'
                 WHERE s.STATUS='ENDED'
                   AND s.STARTS_AT >= ? AND s.STARTS_AT < ?
                 GROUP BY s.CLASSROOM_ID
                """, Timestamp.from(from), Timestamp.from(to));
        for (Map<String, Object> row : onlineRows) {
            Metrics value = metrics.get(string(row, "CLASSROOM_ID"));
            if (value == null) continue;
            value.completedOnlineSessions = number(row, "SESSION_COUNT");
            value.onlineLearnerParticipants = number(row, "PARTICIPANT_COUNT");
            value.participantsMeetingHalfDuration = number(row, "HALF_DURATION_COUNT");
            value.averageOnlineParticipationPercent = decimal(row, "AVG_PARTICIPATION_PERCENT");
        }

        return metrics.values().stream().map(value -> new ClassroomOperationalSummary(
                value.classroomId, value.classroomTitle, value.academicYearTitle, value.gradeCode,
                value.manualSessions, value.manualMarkedRecords, value.presentRecords, value.absentRecords,
                value.lateRecords, value.excusedRecords, value.completedOnlineSessions,
                value.onlineLearnerParticipants, value.participantsMeetingHalfDuration,
                rate(value.participantsMeetingHalfDuration, value.onlineLearnerParticipants),
                value.averageOnlineParticipationPercent)).toList();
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

    private static BigDecimal decimal(Map<String, Object> row, String key) {
        Object value = row.get(key);
        if (value instanceof BigDecimal decimal) return decimal.setScale(2, RoundingMode.HALF_UP);
        return value instanceof Number number
                ? BigDecimal.valueOf(number.doubleValue()).setScale(2, RoundingMode.HALF_UP) : null;
    }

    private static BigDecimal rate(long numerator, long denominator) {
        return denominator == 0 ? null : BigDecimal.valueOf(numerator).multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(denominator), 2, RoundingMode.HALF_UP);
    }

    private static final class Metrics {
        String classroomId, classroomTitle, academicYearTitle, gradeCode;
        long manualSessions, manualMarkedRecords, presentRecords, absentRecords, lateRecords, excusedRecords;
        long completedOnlineSessions, onlineLearnerParticipants, participantsMeetingHalfDuration;
        BigDecimal averageOnlineParticipationPercent;
    }

    public record ClassroomOperationalSummary(String classroomId, String classroomTitle,
            String academicYearTitle, String gradeCode, long manualAttendanceSessions,
            long manualMarkedRecords, long presentRecords, long absentRecords, long lateRecords,
            long excusedRecords, long completedOnlineSessions, long onlineLearnerParticipants,
            long participantsMeetingHalfDuration, BigDecimal halfDurationRatePercent,
            BigDecimal averageOnlineParticipationPercent) { }
}
