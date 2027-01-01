package io.prouzal.app.academic;

import io.prouzal.kernel.audit.AuditService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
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

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('ADMIN')")
public class ClassroomOfferingController {
    private final JdbcTemplate jdbc;
    private final AuditService audit;

    @Autowired
    public ClassroomOfferingController(JdbcTemplate jdbc, AuditService audit) {
        this.jdbc = jdbc;
        this.audit = audit;
    }

    ClassroomOfferingController(JdbcTemplate jdbc) { this(jdbc, null); }

    @GetMapping("/classes/{classId}/offerings")
    public List<ClassroomOffering> offerings(@PathVariable String classId) {
        validateId(classId);
        requireClass(classId);
        return jdbc.query("""
                SELECT ID,CLASSROOM_ID,COURSE_ID,STATUS,STARTED_AT,ENDED_AT
                  FROM SCHOOL_CLASSROOM_OFFERINGS
                 WHERE CLASSROOM_ID=?
                 ORDER BY STARTED_AT DESC, ID
                """, (r,n) -> new ClassroomOffering(r.getString("ID"), r.getString("CLASSROOM_ID"),
                r.getString("COURSE_ID"), r.getString("STATUS"), r.getTimestamp("STARTED_AT").toInstant(),
                r.getTimestamp("ENDED_AT") == null ? null : r.getTimestamp("ENDED_AT").toInstant()), classId);
    }

    @GetMapping("/offerings/{offeringId}/teachers")
    public List<OfferingTeacher> teachers(@PathVariable String offeringId) {
        validateId(offeringId);
        requireOffering(offeringId);
        return jdbc.query("""
                SELECT ID,OFFERING_ID,TEACHER_SUBJECT,STARTED_AT,ENDED_AT,ASSIGNED_BY
                  FROM SCHOOL_CLASSROOM_OFFERING_TEACHERS
                 WHERE OFFERING_ID=?
                 ORDER BY STARTED_AT,ID
                """, (r,n) -> new OfferingTeacher(r.getString("ID"), r.getString("OFFERING_ID"),
                r.getString("TEACHER_SUBJECT"), r.getTimestamp("STARTED_AT").toInstant(),
                r.getTimestamp("ENDED_AT") == null ? null : r.getTimestamp("ENDED_AT").toInstant(),
                r.getString("ASSIGNED_BY")), offeringId);
    }

    @PostMapping("/offerings/{offeringId}/teachers")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public OfferingTeacher assignTeacher(@PathVariable String offeringId,
            @Valid @RequestBody AssignTeacher request, JwtAuthenticationToken authentication) {
        validateId(offeringId);
        String assignedBy = subject(authentication);
        String classroomId = activeOfferingClass(offeringId);
        String teacher = request.teacherSubject().trim();
        try {
            // Lock the roster row so a concurrent membership removal cannot leave a dangling assignment.
            jdbc.queryForObject("""
                    SELECT ID FROM SCHOOL_CLASSROOM_MEMBERS
                     WHERE CLASSROOM_ID=? AND USER_SUBJECT=? AND MEMBER_ROLE='TEACHER'
                     FOR UPDATE
                    """, String.class, classroomId, teacher);
        } catch (org.springframework.dao.EmptyResultDataAccessException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Teacher must be an active teacher member of the offering classroom");
        }
        String id = UUID.randomUUID().toString();
        Instant startedAt = Instant.now();
        try {
            jdbc.update("""
                    INSERT INTO SCHOOL_CLASSROOM_OFFERING_TEACHERS
                        (ID,OFFERING_ID,TEACHER_SUBJECT,STARTED_AT,ASSIGNED_BY)
                    VALUES (?,?,?,?,?)
                    """, id, offeringId, teacher, java.sql.Timestamp.from(startedAt), assignedBy);
        } catch (org.springframework.dao.DuplicateKeyException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Teacher is already assigned to this active offering");
        }
        recordAudit(assignedBy, "OFFERING_TEACHER_ASSIGNED", "OFFERING_TEACHER_ASSIGNMENT", id,
                "offeringId=" + offeringId);
        return new OfferingTeacher(id, offeringId, teacher, startedAt, null, assignedBy);
    }

    @DeleteMapping("/offerings/{offeringId}/teachers/{assignmentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void endTeacherAssignment(@PathVariable String offeringId, @PathVariable String assignmentId) {
        validateId(offeringId);
        validateId(assignmentId);
        requireOffering(offeringId);
        int updated = jdbc.update("""
                UPDATE SCHOOL_CLASSROOM_OFFERING_TEACHERS
                   SET ENDED_AT=SYSTIMESTAMP
                 WHERE ID=? AND OFFERING_ID=? AND ENDED_AT IS NULL
                """, assignmentId, offeringId);
        if (updated == 0) {
            Integer exists = jdbc.queryForObject("""
                    SELECT COUNT(*) FROM SCHOOL_CLASSROOM_OFFERING_TEACHERS
                     WHERE ID=? AND OFFERING_ID=?
                    """, Integer.class, assignmentId, offeringId);
            if (exists == null || exists == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Teacher assignment has already ended");
        }
        recordAudit(currentActor(), "OFFERING_TEACHER_ASSIGNMENT_ENDED", "OFFERING_TEACHER_ASSIGNMENT",
                assignmentId, "offeringId=" + offeringId);
    }

    private String currentActor() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication == null ? null : authentication.getName();
    }

    private void recordAudit(String actor, String action, String entityType, String entityId, String details) {
        if (audit != null) audit.record(actor, action, entityType, entityId, "SUCCESS", null, details);
    }

    private String activeOfferingClass(String offeringId) {
        try {
            return jdbc.queryForObject("""
                    SELECT CLASSROOM_ID FROM SCHOOL_CLASSROOM_OFFERINGS
                     WHERE ID=? AND STATUS='ACTIVE'
                     FOR UPDATE
                    """, String.class, offeringId);
        } catch (org.springframework.dao.EmptyResultDataAccessException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Active classroom offering not found");
        }
    }

    private void requireOffering(String offeringId) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM SCHOOL_CLASSROOM_OFFERINGS WHERE ID=?",
                Integer.class, offeringId);
        if (count == null || count == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }

    private void requireClass(String classId) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM SCHOOL_CLASSROOMS WHERE ID=?",
                Integer.class, classId);
        if (count == null || count == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }

    private String subject(JwtAuthenticationToken authentication) {
        String value = authentication == null ? null : authentication.getToken().getSubject();
        if (value == null || value.isBlank()) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        return value;
    }

    private void validateId(String value) {
        try { UUID.fromString(value); }
        catch (IllegalArgumentException ex) { throw new ResponseStatusException(HttpStatus.NOT_FOUND); }
    }

    public record AssignTeacher(@NotBlank @Size(max=255) String teacherSubject) {}
    public record ClassroomOffering(String id, String classroomId, String courseId, String status,
                                    Instant startedAt, Instant endedAt) {}
    public record OfferingTeacher(String id, String offeringId, String teacherSubject, Instant startedAt,
                                  Instant endedAt, String assignedBy) {}
}
