package io.prouzal.app.analytics;

import io.prouzal.catalog.application.CourseCatalogService;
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
public class AdminAttendanceAnalyticsController {
    private static final Duration MAX_RANGE = Duration.ofDays(366);
    private final JdbcTemplate jdbc;
    private final CourseCatalogService courses;

    public AdminAttendanceAnalyticsController(JdbcTemplate jdbc, CourseCatalogService courses) {
        this.jdbc = jdbc;
        this.courses = courses;
    }

    @GetMapping("/attendance-performance")
    public List<CourseAttendancePerformance> attendancePerformance(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
        Instant now = Instant.now();
        if (from == null || to == null || !from.isBefore(to) || to.isAfter(now.plusSeconds(60))
                || Duration.between(from, to).compareTo(MAX_RANGE) > 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Date range must be valid, not in the future, and no longer than 366 days");
        }

        Map<String, MutableMetrics> metrics = new LinkedHashMap<>();
        List<Map<String, Object>> manualRows = jdbc.queryForList("""
                SELECT s.COURSE_ID COURSE_ID,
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
                 GROUP BY s.COURSE_ID
                """, Timestamp.from(from), Timestamp.from(to));
        for (Map<String, Object> row : manualRows) {
            MutableMetrics value = metrics.computeIfAbsent(string(row, "COURSE_ID"), ignored -> new MutableMetrics());
            value.manualSessions = number(row, "SESSION_COUNT");
            value.markedRecords = number(row, "MARKED_COUNT");
            value.present = number(row, "PRESENT_COUNT");
            value.absent = number(row, "ABSENT_COUNT");
            value.late = number(row, "LATE_COUNT");
            value.excused = number(row, "EXCUSED_COUNT");
        }

        List<Map<String, Object>> onlineRows = jdbc.queryForList("""
                SELECT s.COURSE_ID COURSE_ID,
                       COUNT(DISTINCT s.ID) SESSION_COUNT,
                       COUNT(p.ID) PARTICIPANT_COUNT,
                       COUNT(CASE WHEN p.ID IS NOT NULL AND p.DURATION_SECONDS >=
                           CEIL((CAST(s.ENDS_AT AS DATE)-CAST(s.STARTS_AT AS DATE))*86400*0.5)
                           THEN 1 END) THRESHOLD_COUNT,
                       AVG(CASE WHEN p.ID IS NOT NULL THEN LEAST(100,
                           p.DURATION_SECONDS / NULLIF((CAST(s.ENDS_AT AS DATE)-CAST(s.STARTS_AT AS DATE))*86400,0)*100)
                           END) AVG_PARTICIPATION_PERCENT
                  FROM SCHOOL_ONLINE_SESSIONS s
                  LEFT JOIN SCHOOL_ONLINE_PARTICIPANTS p
                    ON p.SESSION_ID=s.ID AND p.MEMBER_ROLE='LEARNER'
                 WHERE s.STATUS='ENDED'
                   AND s.STARTS_AT >= ? AND s.STARTS_AT < ?
                 GROUP BY s.COURSE_ID
                """, Timestamp.from(from), Timestamp.from(to));
        for (Map<String, Object> row : onlineRows) {
            MutableMetrics value = metrics.computeIfAbsent(string(row, "COURSE_ID"), ignored -> new MutableMetrics());
            value.onlineSessions = number(row, "SESSION_COUNT");
            value.onlineParticipants = number(row, "PARTICIPANT_COUNT");
            value.onlineThresholdReached = number(row, "THRESHOLD_COUNT");
            value.averageOnlineParticipationPercent = decimal(row, "AVG_PARTICIPATION_PERCENT");
        }

        if (metrics.isEmpty()) return List.of();
        List<String> courseIds = new ArrayList<>(metrics.keySet());
        Map<String, String> titles = new LinkedHashMap<>();
        courses.findSummariesByIds(courseIds, null)
                .forEach(course -> titles.put(course.id(), course.title()));

        return metrics.entrySet().stream()
                .map(entry -> {
                    MutableMetrics m = entry.getValue();
                    BigDecimal thresholdRate = m.onlineParticipants == 0 ? null
                            : BigDecimal.valueOf(m.onlineThresholdReached)
                                    .multiply(BigDecimal.valueOf(100))
                                    .divide(BigDecimal.valueOf(m.onlineParticipants), 2, RoundingMode.HALF_UP);
                    return new CourseAttendancePerformance(entry.getKey(),
                            titles.getOrDefault(entry.getKey(), "دوره نامشخص"),
                            m.manualSessions, m.markedRecords, m.present, m.absent, m.late, m.excused,
                            m.onlineSessions, m.onlineParticipants, m.onlineThresholdReached,
                            thresholdRate, m.averageOnlineParticipationPercent);
                })
                .sorted(java.util.Comparator.comparing(CourseAttendancePerformance::courseTitle)
                        .thenComparing(CourseAttendancePerformance::courseId))
                .toList();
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
        return value instanceof BigDecimal decimal ? decimal.setScale(2, RoundingMode.HALF_UP)
                : value instanceof Number number ? BigDecimal.valueOf(number.doubleValue()).setScale(2, RoundingMode.HALF_UP)
                : null;
    }

    private static final class MutableMetrics {
        long manualSessions, markedRecords, present, absent, late, excused;
        long onlineSessions, onlineParticipants, onlineThresholdReached;
        BigDecimal averageOnlineParticipationPercent;
    }

    public record CourseAttendancePerformance(String courseId, String courseTitle,
            long manualAttendanceSessions, long manualMarkedRecords, long presentRecords,
            long absentRecords, long lateRecords, long excusedRecords,
            long completedOnlineSessions, long onlineLearnerParticipants,
            long participantsMeetingHalfDuration, BigDecimal halfDurationRatePercent,
            BigDecimal averageOnlineParticipationPercent) {
    }
}
