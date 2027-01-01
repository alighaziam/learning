package io.prouzal.app.academic;

import io.prouzal.kernel.audit.AuditService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class ClassScheduleController {
    private final JdbcTemplate jdbc;
    private final AuditService audit;

    @Autowired
    public ClassScheduleController(JdbcTemplate jdbc, AuditService audit) {
        this.jdbc = jdbc;
        this.audit = audit;
    }

    ClassScheduleController(JdbcTemplate jdbc) { this(jdbc, null); }

    @GetMapping("/admin/classes/{classId}/schedule")
    @PreAuthorize("hasRole('ADMIN')")
    public List<ScheduleEntry> adminSchedule(@PathVariable String classId) {
        validateId(classId);
        requireClass(classId);
        return listForClass(classId);
    }

    @PostMapping("/admin/classes/{classId}/schedule")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public ScheduleEntry create(@PathVariable String classId, @Valid @RequestBody ScheduleRequest request) {
        validateId(classId);
        requireClass(classId);
        validateAssignment(classId, request.courseId(), request.teacherSubject());
        lockScheduleScope(classId, request.teacherSubject());
        int start = minutes(request.startsAt());
        int end = minutes(request.endsAt());
        if (end <= start) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "End time must be after start time");
        ensureNoConflict(classId, request.teacherSubject(), request.dayOfWeek(), start, end, null);
        String id = UUID.randomUUID().toString();
        jdbc.update("INSERT INTO SCHOOL_CLASS_SCHEDULES (ID,CLASSROOM_ID,COURSE_ID,TEACHER_SUBJECT,DAY_OF_WEEK,START_MINUTE,END_MINUTE,ROOM_LABEL,CREATED_AT) VALUES (?,?,?,?,?,?,?,?,SYSTIMESTAMP)",
                id, classId, request.courseId(), request.teacherSubject().trim(), request.dayOfWeek(), start, end, normalizeRoom(request.roomLabel()));
        recordAudit("CLASS_SCHEDULE_CREATED", "CLASS_SCHEDULE", id,
                "classroomId=" + classId + ";courseId=" + request.courseId() + ";dayOfWeek=" + request.dayOfWeek());
        return new ScheduleEntry(id, classId, request.courseId(), request.teacherSubject().trim(), request.dayOfWeek(),
                request.startsAt(), request.endsAt(), normalizeRoom(request.roomLabel()));
    }

    @PutMapping("/admin/classes/{classId}/schedule/{scheduleId}")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public ScheduleEntry update(@PathVariable String classId, @PathVariable String scheduleId,
                                @Valid @RequestBody ScheduleRequest request) {
        validateId(classId); validateId(scheduleId); requireClass(classId);
        validateAssignment(classId, request.courseId(), request.teacherSubject());
        lockScheduleScope(classId, request.teacherSubject());
        int start = minutes(request.startsAt()), end = minutes(request.endsAt());
        if (end <= start) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "End time must be after start time");
        Integer exists = jdbc.queryForObject("SELECT COUNT(*) FROM SCHOOL_CLASS_SCHEDULES WHERE ID=? AND CLASSROOM_ID=?", Integer.class, scheduleId, classId);
        if (exists == null || exists == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        ensureNoConflict(classId, request.teacherSubject(), request.dayOfWeek(), start, end, scheduleId);
        jdbc.update("UPDATE SCHOOL_CLASS_SCHEDULES SET COURSE_ID=?,TEACHER_SUBJECT=?,DAY_OF_WEEK=?,START_MINUTE=?,END_MINUTE=?,ROOM_LABEL=? WHERE ID=? AND CLASSROOM_ID=?",
                request.courseId(), request.teacherSubject().trim(), request.dayOfWeek(), start, end, normalizeRoom(request.roomLabel()), scheduleId, classId);
        recordAudit("CLASS_SCHEDULE_UPDATED", "CLASS_SCHEDULE", scheduleId,
                "classroomId=" + classId + ";courseId=" + request.courseId() + ";dayOfWeek=" + request.dayOfWeek());
        return new ScheduleEntry(scheduleId, classId, request.courseId(), request.teacherSubject().trim(), request.dayOfWeek(),
                request.startsAt(), request.endsAt(), normalizeRoom(request.roomLabel()));
    }

    @DeleteMapping("/admin/classes/{classId}/schedule/{scheduleId}")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void delete(@PathVariable String classId, @PathVariable String scheduleId) {
        validateId(classId); validateId(scheduleId);
        if (jdbc.update("DELETE FROM SCHOOL_CLASS_SCHEDULES WHERE ID=? AND CLASSROOM_ID=?", scheduleId, classId) == 0)
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        recordAudit("CLASS_SCHEDULE_DELETED", "CLASS_SCHEDULE", scheduleId, "classroomId=" + classId);
    }

    @GetMapping("/teacher/schedule")
    @PreAuthorize("hasRole('TEACHER')")
    public List<ScheduleEntry> teacherSchedule(JwtAuthenticationToken authentication) {
        String teacher = subject(authentication);
        return jdbc.query("SELECT s.ID,s.CLASSROOM_ID,s.COURSE_ID,s.TEACHER_SUBJECT,s.DAY_OF_WEEK,s.START_MINUTE,s.END_MINUTE,s.ROOM_LABEL FROM SCHOOL_CLASS_SCHEDULES s JOIN SCHOOL_CLASSROOM_MEMBERS m ON m.CLASSROOM_ID=s.CLASSROOM_ID AND m.USER_SUBJECT=s.TEACHER_SUBJECT AND m.MEMBER_ROLE='TEACHER' WHERE s.TEACHER_SUBJECT=? ORDER BY s.DAY_OF_WEEK,s.START_MINUTE",
                (r,n) -> map(r.getString(1),r.getString(2),r.getString(3),r.getString(4),r.getInt(5),r.getInt(6),r.getInt(7),r.getString(8)), teacher);
    }

    @GetMapping("/teacher/classes/{classId}/schedule")
    @PreAuthorize("hasRole('TEACHER')")
    public List<ScheduleEntry> teacherClassSchedule(@PathVariable String classId, JwtAuthenticationToken authentication) {
        validateId(classId);
        String teacher = subject(authentication);
        Integer assigned = jdbc.queryForObject("SELECT COUNT(*) FROM SCHOOL_CLASSROOM_MEMBERS WHERE CLASSROOM_ID=? AND USER_SUBJECT=? AND MEMBER_ROLE='TEACHER'", Integer.class, classId, teacher);
        if (assigned == null || assigned == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return listForClass(classId);
    }

    private void recordAudit(String action, String entityType, String entityId, String details) {
        if (audit == null) return;
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        audit.record(authentication == null ? null : authentication.getName(), action, entityType,
                entityId, "SUCCESS", null, details);
    }

    private List<ScheduleEntry> listForClass(String classId) {
        return jdbc.query("SELECT ID,CLASSROOM_ID,COURSE_ID,TEACHER_SUBJECT,DAY_OF_WEEK,START_MINUTE,END_MINUTE,ROOM_LABEL FROM SCHOOL_CLASS_SCHEDULES WHERE CLASSROOM_ID=? ORDER BY DAY_OF_WEEK,START_MINUTE",
                (r,n) -> map(r.getString(1),r.getString(2),r.getString(3),r.getString(4),r.getInt(5),r.getInt(6),r.getInt(7),r.getString(8)), classId);
    }

    private void validateAssignment(String classId, String courseId, String teacher) {
        validateId(courseId);
        Integer course = jdbc.queryForObject("SELECT COUNT(*) FROM SCHOOL_CLASSROOM_COURSES WHERE CLASSROOM_ID=? AND COURSE_ID=?", Integer.class, classId, courseId);
        if (course == null || course == 0) throw new ResponseStatusException(HttpStatus.CONFLICT, "Course is not assigned to this classroom");
        Integer member = jdbc.queryForObject("SELECT COUNT(*) FROM SCHOOL_CLASSROOM_MEMBERS WHERE CLASSROOM_ID=? AND USER_SUBJECT=? AND MEMBER_ROLE='TEACHER'", Integer.class, classId, teacher.trim());
        if (member == null || member == 0) throw new ResponseStatusException(HttpStatus.CONFLICT, "Teacher is not assigned to this classroom");
    }

    private void lockScheduleScope(String classId, String teacher) {
        // Lock every current teacher membership in a stable order so concurrent writes
        // from different classrooms cannot create overlapping sessions for this teacher.
        List<String> lockedClassrooms = jdbc.queryForList(
                "SELECT CLASSROOM_ID FROM SCHOOL_CLASSROOM_MEMBERS WHERE USER_SUBJECT=? AND MEMBER_ROLE='TEACHER' ORDER BY CLASSROOM_ID FOR UPDATE",
                String.class, teacher.trim());
        if (!lockedClassrooms.contains(classId))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Teacher is no longer assigned to this classroom");
        // Also serialize writes within the target classroom, including different teachers.
        jdbc.queryForObject("SELECT ID FROM SCHOOL_CLASSROOMS WHERE ID=? FOR UPDATE", String.class, classId);
    }

    private void ensureNoConflict(String classId, String teacher, int day, int start, int end, String exceptId) {
        String sql = "SELECT COUNT(*) FROM SCHOOL_CLASS_SCHEDULES WHERE DAY_OF_WEEK=? AND START_MINUTE<? AND END_MINUTE>? AND (CLASSROOM_ID=? OR TEACHER_SUBJECT=?)" +
                (exceptId == null ? "" : " AND ID<>?");
        Integer conflicts = exceptId == null
                ? jdbc.queryForObject(sql, Integer.class, day, end, start, classId, teacher.trim())
                : jdbc.queryForObject(sql, Integer.class, day, end, start, classId, teacher.trim(), exceptId);
        if (conflicts != null && conflicts > 0) throw new ResponseStatusException(HttpStatus.CONFLICT, "Schedule overlaps an existing class or teacher session");
    }

    private void requireClass(String classId) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM SCHOOL_CLASSROOMS WHERE ID=?", Integer.class, classId);
        if (count == null || count == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
    private int minutes(LocalTime value) { return value.getHour() * 60 + value.getMinute(); }
    private LocalTime time(int value) { return LocalTime.of(value / 60, value % 60); }
    private ScheduleEntry map(String id,String classId,String courseId,String teacher,int day,int start,int end,String room) {
        return new ScheduleEntry(id,classId,courseId,teacher,day,time(start),time(end),room);
    }
    private String normalizeRoom(String room) { return room == null || room.isBlank() ? null : room.trim(); }
    private String subject(JwtAuthenticationToken auth) {
        String value = auth == null ? null : auth.getToken().getSubject();
        if (value == null || value.isBlank()) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        return value;
    }
    private void validateId(String value) {
        try { UUID.fromString(value); } catch (IllegalArgumentException ex) { throw new ResponseStatusException(HttpStatus.NOT_FOUND); }
    }

    public record ScheduleRequest(@NotBlank String courseId, @NotBlank @Size(max=255) String teacherSubject,
            @Min(1) @Max(7) int dayOfWeek, @NotNull LocalTime startsAt, @NotNull LocalTime endsAt,
            @Size(max=120) String roomLabel) {}
    public record ScheduleEntry(String id,String classroomId,String courseId,String teacherSubject,int dayOfWeek,
            LocalTime startsAt,LocalTime endsAt,String roomLabel) {}
}
