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
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@PreAuthorize("hasRole('ADMIN')")
@RequestMapping("/api/v1/admin/analytics")
public class AdminOnlineAttendanceAnalyticsController {
    private static final Duration MAX_RANGE = Duration.ofDays(366);
    private final JdbcTemplate jdbc;
    private final CourseCatalogService courses;

    public AdminOnlineAttendanceAnalyticsController(JdbcTemplate jdbc, CourseCatalogService courses) {
        this.jdbc = jdbc;
        this.courses = courses;
    }

    @GetMapping("/online-attendance")
    public List<CourseOnlineAttendancePerformance> onlineAttendance(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
        Instant now = Instant.now();
        if (from == null || to == null || !from.isBefore(to) || to.isAfter(now.plusSeconds(60))
                || Duration.between(from, to).compareTo(MAX_RANGE) > 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Date range must be valid, not in the future, and no longer than 366 days");
        }

        String sql = """
                WITH participant_stats AS (
                    SELECT s.COURSE_ID,
                           COUNT(CASE WHEN p.MEMBER_ROLE='LEARNER' THEN 1 END) LEARNER_PARTICIPANTS,
                           COUNT(CASE WHEN p.MEMBER_ROLE='LEARNER'
                               AND p.DURATION_SECONDS >= CEIL(
                                   (CAST(s.ENDS_AT AS DATE)-CAST(s.STARTS_AT AS DATE))*43200)
                               THEN 1 END) QUALIFIED_ATTENDANCE,
                           AVG(CASE WHEN p.MEMBER_ROLE='LEARNER' THEN p.DURATION_SECONDS END) AVG_DURATION
                    FROM SCHOOL_ONLINE_SESSIONS s
                    LEFT JOIN SCHOOL_ONLINE_PARTICIPANTS p ON p.SESSION_ID=s.ID
                    WHERE s.STARTS_AT>=? AND s.STARTS_AT<?
                    GROUP BY s.COURSE_ID
                ),
                attendance_stats AS (
                    SELECT s.COURSE_ID,
                           COUNT(r.ID) MARKED_RECORDS,
                           COUNT(CASE WHEN r.STATUS='PRESENT' THEN 1 END) PRESENT_RECORDS,
                           COUNT(CASE WHEN r.STATUS='ABSENT' THEN 1 END) ABSENT_RECORDS,
                           COUNT(CASE WHEN r.STATUS='LATE' THEN 1 END) LATE_RECORDS,
                           COUNT(CASE WHEN r.STATUS='EXCUSED' THEN 1 END) EXCUSED_RECORDS
                    FROM SCHOOL_ONLINE_SESSIONS s
                    JOIN SCHOOL_ATTENDANCE_SESSIONS a ON a.ONLINE_SESSION_ID=s.ID
                    LEFT JOIN SCHOOL_ATTENDANCE_RECORDS r ON r.SESSION_ID=a.ID
                    WHERE s.STARTS_AT>=? AND s.STARTS_AT<?
                    GROUP BY s.COURSE_ID
                )
                SELECT s.COURSE_ID,
                       COUNT(DISTINCT s.ID) SESSION_COUNT,
                       COUNT(DISTINCT CASE WHEN s.STATUS='ENDED' THEN s.ID END) ENDED_SESSION_COUNT,
                       NVL(p.LEARNER_PARTICIPANTS,0) LEARNER_PARTICIPANTS,
                       NVL(p.QUALIFIED_ATTENDANCE,0) QUALIFIED_ATTENDANCE,
                       p.AVG_DURATION,
                       NVL(a.MARKED_RECORDS,0) MARKED_RECORDS,
                       NVL(a.PRESENT_RECORDS,0) PRESENT_RECORDS,
                       NVL(a.ABSENT_RECORDS,0) ABSENT_RECORDS,
                       NVL(a.LATE_RECORDS,0) LATE_RECORDS,
                       NVL(a.EXCUSED_RECORDS,0) EXCUSED_RECORDS
                FROM SCHOOL_ONLINE_SESSIONS s
                LEFT JOIN participant_stats p ON p.COURSE_ID=s.COURSE_ID
                LEFT JOIN attendance_stats a ON a.COURSE_ID=s.COURSE_ID
                WHERE s.STARTS_AT>=? AND s.STARTS_AT<?
                GROUP BY s.COURSE_ID,p.LEARNER_PARTICIPANTS,p.QUALIFIED_ATTENDANCE,p.AVG_DURATION,
                         a.MARKED_RECORDS,a.PRESENT_RECORDS,a.ABSENT_RECORDS,a.LATE_RECORDS,a.EXCUSED_RECORDS
                ORDER BY s.COURSE_ID
                """;

        List<CourseOnlineAttendancePerformance> summaries = jdbc.query(sql, (rs, row) ->
                new CourseOnlineAttendancePerformance(
                        rs.getString("COURSE_ID"),
                        rs.getLong("SESSION_COUNT"),
                        rs.getLong("ENDED_SESSION_COUNT"),
                        rs.getLong("LEARNER_PARTICIPANTS"),
                        rs.getLong("QUALIFIED_ATTENDANCE"),
                        rs.getBigDecimal("AVG_DURATION"),
                        rs.getLong("MARKED_RECORDS"),
                        rs.getLong("PRESENT_RECORDS"),
                        rs.getLong("ABSENT_RECORDS"),
                        rs.getLong("LATE_RECORDS"),
                        rs.getLong("EXCUSED_RECORDS")),
                from, to, from, to, from, to);

        if (summaries.isEmpty()) return List.of();
        List<String> courseIds = summaries.stream().map(CourseOnlineAttendancePerformance::courseId).distinct().toList();
        Map<String, String> titles = courses.findSummariesByIds(courseIds, null).stream()
                .collect(Collectors.toMap(course -> course.id(), course -> course.title(), (left, right) -> left));

        return summaries.stream()
                .map(row -> row.withCourseTitle(titles.getOrDefault(row.courseId(), "دوره نامشخص")))
                .toList();
    }

    public record CourseOnlineAttendancePerformance(
            String courseId, String courseTitle, long sessionCount, long endedSessionCount,
            long learnerParticipants, long qualifiedAttendance, BigDecimal averageDurationSeconds,
            long markedRecords, long presentRecords, long absentRecords, long lateRecords, long excusedRecords) {
        CourseOnlineAttendancePerformance(String courseId, long sessionCount, long endedSessionCount,
                long learnerParticipants, long qualifiedAttendance, BigDecimal averageDurationSeconds,
                long markedRecords, long presentRecords, long absentRecords, long lateRecords, long excusedRecords) {
            this(courseId, "دوره نامشخص", sessionCount, endedSessionCount, learnerParticipants,
                    qualifiedAttendance, averageDurationSeconds, markedRecords, presentRecords,
                    absentRecords, lateRecords, excusedRecords);
        }

        CourseOnlineAttendancePerformance withCourseTitle(String title) {
            return new CourseOnlineAttendancePerformance(courseId, title, sessionCount, endedSessionCount,
                    learnerParticipants, qualifiedAttendance, averageDurationSeconds, markedRecords,
                    presentRecords, absentRecords, lateRecords, excusedRecords);
        }
    }
}
