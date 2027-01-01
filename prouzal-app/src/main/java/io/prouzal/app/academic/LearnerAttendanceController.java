package io.prouzal.app.academic;

import io.prouzal.catalog.api.dto.CourseResponse;
import io.prouzal.catalog.application.CourseCatalogService;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.beans.factory.annotation.Autowired;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/me/attendance")
@PreAuthorize("hasRole('LEARNER')")
public class LearnerAttendanceController {
    private static final int ORACLE_IN_LIMIT = 900;

    private static final Logger log = LoggerFactory.getLogger(LearnerAttendanceController.class);
    private final JdbcTemplate jdbc;
    private final CourseCatalogService catalog;
    private final LearnerAttendanceReadAuditRecorder readAudit;

    public LearnerAttendanceController(JdbcTemplate jdbc, CourseCatalogService catalog) {
        this(jdbc, catalog, null);
    }

    @Autowired
    public LearnerAttendanceController(JdbcTemplate jdbc, CourseCatalogService catalog,
                                       LearnerAttendanceReadAuditRecorder readAudit) {
        this.jdbc = jdbc;
        this.catalog = catalog;
        this.readAudit = readAudit;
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

        String dateFilters = (from == null ? "" : " AND s.ATTENDANCE_DATE>=?")
                + (to == null ? "" : " AND s.ATTENDANCE_DATE<=?");
        List<Object> dateArgs = new ArrayList<>();
        if (from != null) dateArgs.add(java.sql.Date.valueOf(from));
        if (to != null) dateArgs.add(java.sql.Date.valueOf(to));

        List<String> matchingCourseIds = null;
        Map<String, String> courseTitles = new LinkedHashMap<>();
        if (!term.isEmpty()) {
            List<Object> lookupArgs = new ArrayList<>();
            lookupArgs.add(subject);
            lookupArgs.addAll(dateArgs);
            List<String> candidateCourseIds = jdbc.queryForList(
                    "SELECT DISTINCT s.COURSE_ID FROM SCHOOL_ATTENDANCE_RECORDS r "
                            + "JOIN SCHOOL_ATTENDANCE_SESSIONS s ON s.ID=r.SESSION_ID "
                            + "WHERE r.LEARNER_SUBJECT=?" + dateFilters,
                    String.class, lookupArgs.toArray());
            if (candidateCourseIds.isEmpty()) {
                return audited(subject, emptyPage(page, size));
            }
            List<CourseResponse> matchingCourses = catalog.findSummariesByIds(candidateCourseIds, term);
            if (matchingCourses.isEmpty()) {
                return emptyPage(page, size);
            }
            matchingCourseIds = matchingCourses.stream().map(CourseResponse::id).distinct().toList();
            matchingCourses.forEach(course -> courseTitles.put(course.id(), course.title()));
        }

        String courseFilter = matchingCourseIds == null ? ""
                : " AND (" + inPredicate("s.COURSE_ID", matchingCourseIds.size()) + ")";
        List<Object> args = new ArrayList<>();
        args.add(subject);
        args.addAll(dateArgs);
        if (matchingCourseIds != null) args.addAll(matchingCourseIds);

        String fromSql = " FROM SCHOOL_ATTENDANCE_RECORDS r "
                + "JOIN SCHOOL_ATTENDANCE_SESSIONS s ON s.ID=r.SESSION_ID "
                + "LEFT JOIN SCHOOL_CLASSROOMS cl ON cl.ID=s.CLASSROOM_ID "
                + "WHERE r.LEARNER_SUBJECT=?" + dateFilters + courseFilter;

        Long total = jdbc.queryForObject("SELECT COUNT(*)" + fromSql, Long.class, args.toArray());
        Map<String, Object> summary = jdbc.queryForMap(
                "SELECT COUNT(*) TOTAL, "
                        + "COUNT(CASE WHEN r.STATUS='PRESENT' THEN 1 END) PRESENT_COUNT, "
                        + "COUNT(CASE WHEN r.STATUS='ABSENT' THEN 1 END) ABSENT_COUNT, "
                        + "COUNT(CASE WHEN r.STATUS='LATE' THEN 1 END) LATE_COUNT, "
                        + "COUNT(CASE WHEN r.STATUS='EXCUSED' THEN 1 END) EXCUSED_COUNT"
                        + fromSql, args.toArray());

        String sql = "SELECT s.ID SESSION_ID,s.ATTENDANCE_DATE,s.COURSE_ID,"
                + "s.CLASSROOM_ID,cl.TITLE CLASSROOM_TITLE,r.STATUS,r.NOTE,r.MARKED_AT"
                + fromSql
                + " ORDER BY s.ATTENDANCE_DATE DESC,s.ID DESC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY";
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add((long) page * size);
        pageArgs.add(size);
        List<AttendanceRecord> rawRecords = jdbc.query(sql, (rs, row) -> new AttendanceRecord(
                rs.getString("SESSION_ID"), rs.getDate("ATTENDANCE_DATE").toLocalDate(),
                rs.getString("COURSE_ID"), null,
                rs.getString("CLASSROOM_ID"), rs.getString("CLASSROOM_TITLE"),
                rs.getString("STATUS"), rs.getString("NOTE"),
                rs.getTimestamp("MARKED_AT") == null ? null : rs.getTimestamp("MARKED_AT").toInstant()),
                pageArgs.toArray());

        if (!rawRecords.isEmpty()) {
            List<String> pageCourseIds = rawRecords.stream().map(AttendanceRecord::courseId).distinct().toList();
            catalog.findSummariesByIds(pageCourseIds, "").forEach(course -> courseTitles.put(course.id(), course.title()));
        }
        List<AttendanceRecord> records = rawRecords.stream().map(record -> new AttendanceRecord(
                record.sessionId(), record.date(), record.courseId(),
                courseTitles.getOrDefault(record.courseId(), record.courseId()),
                record.classroomId(), record.classroomTitle(), record.status(), record.note(), record.markedAt()
        )).toList();

        long totalElements = total == null ? 0 : total;
        return audited(subject, new AttendancePage(records, new AttendanceSummary(number(summary, "TOTAL"),
                number(summary, "PRESENT_COUNT"), number(summary, "ABSENT_COUNT"),
                number(summary, "LATE_COUNT"), number(summary, "EXCUSED_COUNT")),
                page, size, totalElements, (int) Math.ceil((double) totalElements / size)));
    }

    private AttendancePage audited(String learner, AttendancePage result) {
        if (readAudit != null) {
            try {
                readAudit.recordRead(learner, result.page(), result.size(), result.items().size());
            } catch (RuntimeException exception) {
                log.error("Unable to persist learner attendance read audit event", exception);
            }
        }
        return result;
    }

    private String inPredicate(String column, int valueCount) {
        List<String> groups = new ArrayList<>();
        for (int remaining = valueCount; remaining > 0; remaining -= ORACLE_IN_LIMIT) {
            groups.add(column + " IN (" + placeholders(Math.min(remaining, ORACLE_IN_LIMIT)) + ")");
        }
        return String.join(" OR ", groups);
    }

    private String placeholders(int count) {
        return String.join(",", java.util.Collections.nCopies(count, "?"));
    }

    private AttendancePage emptyPage(int page, int size) {
        return new AttendancePage(List.of(), new AttendanceSummary(0, 0, 0, 0, 0),
                page, size, 0, 0);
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