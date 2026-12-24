package io.prouzal.app.academic;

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
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/me/attendance")
@PreAuthorize("isAuthenticated()")
public class LearnerAttendanceController {
    private final JdbcTemplate jdbc;

    public LearnerAttendanceController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping
    public AttendancePage getAttendance(@RequestParam(required = false) String q,
                                        @RequestParam(required = false) LocalDate from,
                                        @RequestParam(required = false) LocalDate to,
                                        @RequestParam(defaultValue = "0") int page,
                                        @RequestParam(defaultValue = "20") int size,
                                        JwtAuthenticationToken authentication) {
        if (page < 0 || size < 1 || size > 100 || (from != null && to != null && from.isAfter(to))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid attendance filters or paging");
        }
        String subject = authentication == null ? null : authentication.getToken().getSubject();
        if (subject == null || subject.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
        String term = q == null ? "" : q.trim();
        if (term.length() > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Search term must not exceed 100 characters");
        }
        String filters = (term.isEmpty() ? "" : " AND LOWER(NVL(co.TITLE,' ')) LIKE LOWER(?) ESCAPE '\\'")
                + (from == null ? "" : " AND s.ATTENDANCE_DATE>=?")
                + (to == null ? "" : " AND s.ATTENDANCE_DATE<=?");
        List<Object> filterArgs = new ArrayList<>();
        if (!term.isEmpty()) filterArgs.add("%" + escapeLike(term) + "%");
        if (from != null) filterArgs.add(java.sql.Date.valueOf(from));
        if (to != null) filterArgs.add(java.sql.Date.valueOf(to));

        String fromSql = " FROM SCHOOL_ATTENDANCE_RECORDS r "
                + "JOIN SCHOOL_ATTENDANCE_SESSIONS s ON s.ID=r.SESSION_ID "
                + "LEFT JOIN CATALOG_COURSES co ON co.ID=s.COURSE_ID "
                + "LEFT JOIN SCHOOL_CLASSROOMS cl ON cl.ID=s.CLASSROOM_ID "
                + "WHERE r.LEARNER_SUBJECT=?" + filters;
        List<Object> args = new ArrayList<>();
        args.add(subject);
        args.addAll(filterArgs);

        Long total = jdbc.queryForObject("SELECT COUNT(*)" + fromSql, Long.class, args.toArray());
        Map<String, Object> summary = jdbc.queryForMap(
                "SELECT COUNT(*) TOTAL, "
                        + "COUNT(CASE WHEN r.STATUS='PRESENT' THEN 1 END) PRESENT_COUNT, "
                        + "COUNT(CASE WHEN r.STATUS='ABSENT' THEN 1 END) ABSENT_COUNT, "
                        + "COUNT(CASE WHEN r.STATUS='LATE' THEN 1 END) LATE_COUNT, "
                        + "COUNT(CASE WHEN r.STATUS='EXCUSED' THEN 1 END) EXCUSED_COUNT"
                        + fromSql, args.toArray());

        String sql = "SELECT s.ID SESSION_ID,s.ATTENDANCE_DATE, s.COURSE_ID,co.TITLE COURSE_TITLE,"
                + "s.CLASSROOM_ID,cl.TITLE CLASSROOM_TITLE,r.STATUS,r.NOTE,r.MARKED_AT"
                + fromSql
                + " ORDER BY s.ATTENDANCE_DATE DESC,s.ID DESC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY";
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add((long) page * size);
        pageArgs.add(size);
        List<AttendanceRecord> records = jdbc.query(sql, (rs, row) -> new AttendanceRecord(
                rs.getString("SESSION_ID"), rs.getDate("ATTENDANCE_DATE").toLocalDate(),
                rs.getString("COURSE_ID"), rs.getString("COURSE_TITLE"),
                rs.getString("CLASSROOM_ID"), rs.getString("CLASSROOM_TITLE"),
                rs.getString("STATUS"), rs.getString("NOTE"),
                rs.getTimestamp("MARKED_AT") == null ? null : rs.getTimestamp("MARKED_AT").toInstant()),
                pageArgs.toArray());
        long totalElements = total == null ? 0 : total;
        return new AttendancePage(records, new AttendanceSummary(number(summary, "TOTAL"),
                number(summary, "PRESENT_COUNT"), number(summary, "ABSENT_COUNT"),
                number(summary, "LATE_COUNT"), number(summary, "EXCUSED_COUNT")),
                page, size, totalElements, (int) Math.ceil((double) totalElements / size));
    }

    private String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private long number(Map<String, Object> values, String key) {
        Object value = values.get(key);
        return value instanceof Number number ? number.longValue() : 0;
    }

    public record AttendanceRecord(String sessionId, LocalDate date, String courseId, String courseTitle,
                                    String classroomId, String classroomTitle, String status,
                                    String note, Instant markedAt) {}
    public record AttendanceSummary(long total, long present, long absent, long late, long excused) {}
    public record AttendancePage(List<AttendanceRecord> items, AttendanceSummary summary,
                                 int page, int size, long totalElements, int totalPages) {}
}
