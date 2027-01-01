package io.prouzal.app.academic;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import io.prouzal.kernel.audit.AuditService;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.beans.factory.annotation.Autowired;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

@RestController
@RequestMapping("/api/v1/teacher/classes/{classId}/attendance")
@PreAuthorize("hasRole('TEACHER')")
public class TeacherAttendanceController {
    private static final Logger log = LoggerFactory.getLogger(TeacherAttendanceController.class);
    private final JdbcTemplate jdbc;
    private final AuditService audit;
    private final TeacherAttendanceReadAuditRecorder readAudit;

    public TeacherAttendanceController(JdbcTemplate jdbc, AuditService audit) {
        this(jdbc, audit, null);
    }

    @Autowired
    public TeacherAttendanceController(JdbcTemplate jdbc, AuditService audit,
                                       TeacherAttendanceReadAuditRecorder readAudit) {
        this.jdbc = jdbc;
        this.audit = audit;
        this.readAudit = readAudit;
    }

    @GetMapping
    public AttendanceView getAttendance(@PathVariable String classId,
                                        @RequestParam String courseId,
                                        @RequestParam LocalDate date,
                                        JwtAuthenticationToken authentication) {
        validateId(classId);
        validateId(courseId);
        String teacher = subject(authentication);
        requireTeacherAndCourse(classId, courseId, teacher);
        String sessionId = findSession(classId, courseId, date);
        List<AttendanceEntry> learners = jdbc.query(
                "SELECT m.USER_SUBJECT,r.STATUS,r.NOTE,r.MARKED_AT FROM SCHOOL_CLASSROOM_MEMBERS m " +
                "LEFT JOIN SCHOOL_ATTENDANCE_RECORDS r ON r.LEARNER_SUBJECT=m.USER_SUBJECT AND r.SESSION_ID=? " +
                "WHERE m.CLASSROOM_ID=? AND m.MEMBER_ROLE='LEARNER' ORDER BY m.CREATED_AT",
                (row, index) -> new AttendanceEntry(row.getString(1), row.getString(2), row.getString(3),
                        row.getTimestamp(4) == null ? null : row.getTimestamp(4).toInstant()),
                sessionId, classId);
        recordAttendanceRead(teacher, classId, courseId, date, learners.size());
        return new AttendanceView(sessionId, classId, courseId, date, learners);
    }

    @PutMapping
    @Transactional
    public AttendanceView saveAttendance(@PathVariable String classId,
                                          @Valid @RequestBody SaveAttendance request,
                                          JwtAuthenticationToken authentication) {
        validateId(classId);
        validateId(request.courseId());
        String teacher = subject(authentication);
        requireTeacherAndCourse(classId, request.courseId(), teacher);
        if (request.date().isAfter(LocalDate.now())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Attendance cannot be recorded for a future date");
        }
        Set<String> uniqueLearners = new HashSet<>();
        for (AttendanceMark mark : request.records()) {
            if (!uniqueLearners.add(mark.learnerSubject())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Duplicate learner in attendance request");
            }
            Integer member = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM SCHOOL_CLASSROOM_MEMBERS WHERE CLASSROOM_ID=? AND USER_SUBJECT=? AND MEMBER_ROLE='LEARNER'",
                    Integer.class, classId, mark.learnerSubject());
            if (member == null || member == 0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Learner is not a member of this classroom");
            }
        }
        jdbc.update("MERGE INTO SCHOOL_ATTENDANCE_SESSIONS target USING (SELECT ? CLASSROOM_ID, ? COURSE_ID, ? ATTENDANCE_DATE FROM DUAL) src " +
                        "ON (target.CLASSROOM_ID=src.CLASSROOM_ID AND target.COURSE_ID=src.COURSE_ID AND target.ATTENDANCE_DATE=src.ATTENDANCE_DATE) " +
                        "WHEN NOT MATCHED THEN INSERT (ID,CLASSROOM_ID,COURSE_ID,ATTENDANCE_DATE,CREATED_BY,CREATED_AT) " +
                        "VALUES (?,?,?,?,?,SYSTIMESTAMP)",
                classId, request.courseId(), Date.valueOf(request.date()),
                UUID.randomUUID().toString(), classId, request.courseId(), Date.valueOf(request.date()), teacher);
        String sessionId = findSession(classId, request.courseId(), request.date());
        for (AttendanceMark mark : request.records()) {
            jdbc.update("MERGE INTO SCHOOL_ATTENDANCE_RECORDS target USING (SELECT ? SESSION_ID, ? LEARNER_SUBJECT FROM DUAL) src " +
                            "ON (target.SESSION_ID=src.SESSION_ID AND target.LEARNER_SUBJECT=src.LEARNER_SUBJECT) " +
                            "WHEN MATCHED THEN UPDATE SET STATUS=?,NOTE=?,MARKED_BY=?,MARKED_AT=SYSTIMESTAMP " +
                            "WHEN NOT MATCHED THEN INSERT (ID,SESSION_ID,LEARNER_SUBJECT,STATUS,NOTE,MARKED_BY,MARKED_AT) " +
                            "VALUES (?,?,?,?,?,?,SYSTIMESTAMP)",
                    sessionId, mark.learnerSubject(), mark.status(), mark.note(), teacher,
                    UUID.randomUUID().toString(), sessionId, mark.learnerSubject(), mark.status(), mark.note(), teacher);
        }
        audit.record(teacher, "TEACHER_ATTENDANCE_RECORDED", "ATTENDANCE_REGISTER", classId,
                "SUCCESS", null, "courseId=" + request.courseId() + ";date=" + request.date()
                        + ";records=" + request.records().size());
        return getAttendance(classId, request.courseId(), request.date(), authentication);
    }

    private void recordAttendanceRead(String teacher, String classId, String courseId,
                                      LocalDate date, int itemCount) {
        if (readAudit == null) return;
        try {
            readAudit.recordRead(teacher, classId, courseId, date.toString(), itemCount);
        } catch (RuntimeException exception) {
            log.error("Unable to persist teacher attendance read audit event", exception);
        }
    }

    private void requireTeacherAndCourse(String classId, String courseId, String teacher) {
        Integer assigned = jdbc.queryForObject(
                "SELECT COUNT(*) FROM SCHOOL_CLASSROOM_MEMBERS WHERE CLASSROOM_ID=? AND USER_SUBJECT=? AND MEMBER_ROLE='TEACHER'",
                Integer.class, classId, teacher);
        if (assigned == null || assigned == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        Integer courseAssigned = jdbc.queryForObject(
                "SELECT COUNT(*) FROM SCHOOL_CLASSROOM_COURSES WHERE CLASSROOM_ID=? AND COURSE_ID=?",
                Integer.class, classId, courseId);
        if (courseAssigned == null || courseAssigned == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }

    private String findSession(String classId, String courseId, LocalDate date) {
        List<String> ids = jdbc.query("SELECT ID FROM SCHOOL_ATTENDANCE_SESSIONS WHERE CLASSROOM_ID=? AND COURSE_ID=? AND ATTENDANCE_DATE=?",
                (row, index) -> row.getString(1), classId, courseId, Date.valueOf(date));
        return ids.isEmpty() ? null : ids.get(0);
    }

    private String subject(JwtAuthenticationToken authentication) {
        String value = authentication == null ? null : authentication.getToken().getSubject();
        if (value == null || value.isBlank()) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        return value;
    }

    private void validateId(String value) {
        try { UUID.fromString(value); } catch (IllegalArgumentException ex) { throw new ResponseStatusException(HttpStatus.NOT_FOUND); }
    }

    public record SaveAttendance(@NotBlank String courseId, @NotNull LocalDate date,
                                 @NotEmpty @Size(max=500) List<@Valid AttendanceMark> records) {}
    public record AttendanceMark(@NotBlank @Size(max=255) String learnerSubject,
                                 @NotBlank @Pattern(regexp="PRESENT|ABSENT|LATE|EXCUSED") String status,
                                 @Size(max=1000) String note) {}
    public record AttendanceView(String sessionId, String classroomId, String courseId,
                                  LocalDate date, List<AttendanceEntry> learners) {}
    public record AttendanceEntry(String learnerSubject, String status, String note, Instant markedAt) {}
}
