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
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.sql.Date;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class AcademicStructureController {
    private final JdbcTemplate jdbc;
    private final AuditService audit;

    @Autowired
    public AcademicStructureController(JdbcTemplate jdbc, AuditService audit) {
        this.jdbc = jdbc;
        this.audit = audit;
    }

    AcademicStructureController(JdbcTemplate jdbc) { this(jdbc, null); }

    @PostMapping("/admin/academic-years")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public AcademicYear createYear(@Valid @RequestBody CreateYear request) {
        if (!request.endsOn().isAfter(request.startsOn())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "End date must be after start date");
        String id = UUID.randomUUID().toString();
        try {
            jdbc.update("INSERT INTO SCHOOL_ACADEMIC_YEARS (ID,TITLE,STARTS_ON,ENDS_ON,STATUS,CREATED_AT) VALUES (?,?,?,?, 'PLANNED', SYSTIMESTAMP)",
                    id, request.title().trim(), Date.valueOf(request.startsOn()), Date.valueOf(request.endsOn()));
        } catch (org.springframework.dao.DuplicateKeyException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Academic year title already exists");
        }
        recordAudit("ACADEMIC_YEAR_CREATED", "ACADEMIC_YEAR", id, "status=PLANNED");
        return new AcademicYear(id, request.title().trim(), request.startsOn(), request.endsOn(), "PLANNED");
    }

    @GetMapping("/admin/academic-years")
    @PreAuthorize("hasRole('ADMIN')")
    public List<AcademicYear> years() {
        return jdbc.query("SELECT ID,TITLE,STARTS_ON,ENDS_ON,STATUS FROM SCHOOL_ACADEMIC_YEARS ORDER BY STARTS_ON DESC FETCH FIRST 100 ROWS ONLY",
                (r,n) -> new AcademicYear(r.getString(1),r.getString(2),r.getDate(3).toLocalDate(),r.getDate(4).toLocalDate(),r.getString(5)));
    }

    @PatchMapping("/admin/academic-years/{yearId}/status")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public AcademicYear changeYearStatus(@PathVariable String yearId, @Valid @RequestBody ChangeYearStatus request) {
        validateId(yearId);
        if (jdbc.update("UPDATE SCHOOL_ACADEMIC_YEARS SET STATUS=? WHERE ID=?", request.status(), yearId) == 0)
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        AcademicYear changed = jdbc.queryForObject("SELECT ID,TITLE,STARTS_ON,ENDS_ON,STATUS FROM SCHOOL_ACADEMIC_YEARS WHERE ID=?",
                (r,n) -> new AcademicYear(r.getString(1),r.getString(2),r.getDate(3).toLocalDate(),r.getDate(4).toLocalDate(),r.getString(5)), yearId);
        recordAudit("ACADEMIC_YEAR_STATUS_CHANGED", "ACADEMIC_YEAR", yearId, "to=" + request.status());
        return changed;
    }

    @PostMapping("/admin/academic-years/{yearId}/classes")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public Classroom createClass(@PathVariable String yearId, @Valid @RequestBody CreateClass request) {
        validateId(yearId);
        if (jdbc.queryForObject("SELECT COUNT(*) FROM SCHOOL_ACADEMIC_YEARS WHERE ID=?", Integer.class, yearId) == 0)
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        String id = UUID.randomUUID().toString();
        try {
            jdbc.update("INSERT INTO SCHOOL_CLASSROOMS (ID,ACADEMIC_YEAR_ID,TITLE,GRADE_CODE,CAPACITY,CREATED_AT) VALUES (?,?,?,?,?,SYSTIMESTAMP)",
                    id, yearId, request.title().trim(), request.gradeCode().trim(), request.capacity());
        } catch (org.springframework.dao.DuplicateKeyException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Class title already exists in this academic year");
        }
        recordAudit("CLASSROOM_CREATED", "CLASSROOM", id, "academicYearId=" + yearId + ";gradeCode=" + request.gradeCode().trim() + ";capacity=" + request.capacity());
        return new Classroom(id, yearId, request.title().trim(), request.gradeCode().trim(), request.capacity(), 0, 0);
    }

    @GetMapping("/admin/academic-years/{yearId}/classes")
    @PreAuthorize("hasRole('ADMIN')")
    public List<Classroom> classes(@PathVariable String yearId) {
        validateId(yearId);
        return jdbc.query("SELECT c.ID,c.ACADEMIC_YEAR_ID,c.TITLE,c.GRADE_CODE,c.CAPACITY,(SELECT COUNT(*) FROM SCHOOL_CLASSROOM_MEMBERS m WHERE m.CLASSROOM_ID=c.ID AND m.MEMBER_ROLE='TEACHER'),(SELECT COUNT(*) FROM SCHOOL_CLASSROOM_MEMBERS m WHERE m.CLASSROOM_ID=c.ID AND m.MEMBER_ROLE='LEARNER') FROM SCHOOL_CLASSROOMS c WHERE c.ACADEMIC_YEAR_ID=? ORDER BY c.GRADE_CODE,c.TITLE FETCH FIRST 100 ROWS ONLY",
                (r,n) -> new Classroom(r.getString(1),r.getString(2),r.getString(3),r.getString(4),r.getInt(5),r.getInt(6),r.getInt(7)), yearId);
    }

    @PostMapping("/admin/classes/{classId}/members")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public Member addMember(@PathVariable String classId, @Valid @RequestBody AddMember request) {
        validateId(classId);
        final Integer capacity;
        try {
            // Serialize roster writes per classroom so concurrent requests cannot exceed learner capacity.
            capacity = jdbc.queryForObject("SELECT CAPACITY FROM SCHOOL_CLASSROOMS WHERE ID=? FOR UPDATE", Integer.class, classId);
        } catch (org.springframework.dao.EmptyResultDataAccessException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        if ("LEARNER".equals(request.role())) {
            Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM SCHOOL_CLASSROOM_MEMBERS WHERE CLASSROOM_ID=? AND MEMBER_ROLE='LEARNER'", Integer.class, classId);
            if (count != null && capacity != null && count >= capacity)
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Class capacity reached");
        }
        String id = UUID.randomUUID().toString();
        try {
            jdbc.update("INSERT INTO SCHOOL_CLASSROOM_MEMBERS (ID,CLASSROOM_ID,USER_SUBJECT,MEMBER_ROLE,CREATED_AT) VALUES (?,?,?,?,SYSTIMESTAMP)",
                    id, classId, request.userSubject().trim(), request.role());
        } catch (org.springframework.dao.DuplicateKeyException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "User is already assigned with this role");
        }
        jdbc.update("""
                INSERT INTO SCHOOL_CLASSROOM_MEMBER_HISTORY
                    (ID,MEMBER_ID,CLASSROOM_ID,USER_SUBJECT,MEMBER_ROLE,STARTED_AT)
                VALUES (?,?,?,?,?,SYSTIMESTAMP)
                """, UUID.randomUUID().toString(), id, classId, request.userSubject().trim(), request.role());
        recordAudit("CLASSROOM_MEMBER_ADDED", "CLASSROOM_MEMBER", id, "classroomId=" + classId + ";role=" + request.role());
        return new Member(id, classId, request.userSubject().trim(), request.role());
    }

    @GetMapping("/admin/classes/{classId}/members")
    @PreAuthorize("hasRole('ADMIN')")
    public List<Member> members(@PathVariable String classId, @RequestParam(required=false) String role) {
        validateId(classId);
        if (jdbc.queryForObject("SELECT COUNT(*) FROM SCHOOL_CLASSROOMS WHERE ID=?", Integer.class, classId) == 0)
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        if (role != null && !role.equals("TEACHER") && !role.equals("LEARNER"))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Role must be TEACHER or LEARNER");
        if (role == null) return jdbc.query("SELECT ID,CLASSROOM_ID,USER_SUBJECT,MEMBER_ROLE FROM SCHOOL_CLASSROOM_MEMBERS WHERE CLASSROOM_ID=? ORDER BY CREATED_AT FETCH FIRST 500 ROWS ONLY",
                (r,n) -> new Member(r.getString(1),r.getString(2),r.getString(3),r.getString(4)), classId);
        return jdbc.query("SELECT ID,CLASSROOM_ID,USER_SUBJECT,MEMBER_ROLE FROM SCHOOL_CLASSROOM_MEMBERS WHERE CLASSROOM_ID=? AND MEMBER_ROLE=? ORDER BY CREATED_AT FETCH FIRST 500 ROWS ONLY",
                (r,n) -> new Member(r.getString(1),r.getString(2),r.getString(3),r.getString(4)), classId, role);
    }

    @DeleteMapping("/admin/classes/{classId}/members/{memberId}")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void removeMember(@PathVariable String classId, @PathVariable String memberId) {
        validateId(classId); validateId(memberId);
        try {
            // Serialize roster removal with adds and course-specific teacher assignment changes.
            jdbc.queryForObject("SELECT ID FROM SCHOOL_CLASSROOMS WHERE ID=? FOR UPDATE", String.class, classId);
            jdbc.queryForObject("SELECT ID FROM SCHOOL_CLASSROOM_MEMBERS WHERE ID=? AND CLASSROOM_ID=? FOR UPDATE",
                    String.class, memberId, classId);
        } catch (org.springframework.dao.EmptyResultDataAccessException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        int closed = jdbc.update("""
                UPDATE SCHOOL_CLASSROOM_MEMBER_HISTORY SET ENDED_AT=SYSTIMESTAMP
                 WHERE MEMBER_ID=? AND CLASSROOM_ID=? AND ENDED_AT IS NULL
                """, memberId, classId);
        if (closed == 0) {
            Integer exists = jdbc.queryForObject("SELECT COUNT(*) FROM SCHOOL_CLASSROOM_MEMBERS WHERE ID=? AND CLASSROOM_ID=?",
                    Integer.class, memberId, classId);
            if (exists == null || exists == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Membership history is missing; removal was not applied");
        }
        // Ending a teacher's classroom membership also ends their active offering assignments.
        jdbc.update("""
                UPDATE SCHOOL_CLASSROOM_OFFERING_TEACHERS
                   SET ENDED_AT=SYSTIMESTAMP
                 WHERE ENDED_AT IS NULL
                   AND TEACHER_SUBJECT IN (
                       SELECT USER_SUBJECT FROM SCHOOL_CLASSROOM_MEMBERS
                        WHERE ID=? AND CLASSROOM_ID=? AND MEMBER_ROLE='TEACHER')
                   AND OFFERING_ID IN (
                       SELECT ID FROM SCHOOL_CLASSROOM_OFFERINGS WHERE CLASSROOM_ID=? AND STATUS='ACTIVE')
                """, memberId, classId, classId);
        if (jdbc.update("DELETE FROM SCHOOL_CLASSROOM_MEMBERS WHERE ID=? AND CLASSROOM_ID=?", memberId, classId) == 0)
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        recordAudit("CLASSROOM_MEMBER_REMOVED", "CLASSROOM_MEMBER", memberId, "classroomId=" + classId);
    }


    @GetMapping("/teacher/classes")
    @PreAuthorize("hasRole('TEACHER')")
    public List<Classroom> teacherClasses(org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken authentication) {
        String subject = currentSubject(authentication);
        return jdbc.query("SELECT c.ID,c.ACADEMIC_YEAR_ID,c.TITLE,c.GRADE_CODE,c.CAPACITY,(SELECT COUNT(*) FROM SCHOOL_CLASSROOM_MEMBERS m WHERE m.CLASSROOM_ID=c.ID AND m.MEMBER_ROLE='TEACHER'),(SELECT COUNT(*) FROM SCHOOL_CLASSROOM_MEMBERS m WHERE m.CLASSROOM_ID=c.ID AND m.MEMBER_ROLE='LEARNER') FROM SCHOOL_CLASSROOMS c JOIN SCHOOL_CLASSROOM_MEMBERS mine ON mine.CLASSROOM_ID=c.ID WHERE mine.USER_SUBJECT=? AND mine.MEMBER_ROLE='TEACHER' ORDER BY c.GRADE_CODE,c.TITLE FETCH FIRST 100 ROWS ONLY",
                (r,n) -> new Classroom(r.getString(1),r.getString(2),r.getString(3),r.getString(4),r.getInt(5),r.getInt(6),r.getInt(7)), subject);
    }

    @GetMapping("/teacher/classes/{classId}/learners")
    @PreAuthorize("hasRole('TEACHER')")
    public List<Member> teacherLearners(@PathVariable String classId,
            org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken authentication) {
        validateId(classId);
        String subject = currentSubject(authentication);
        Integer assigned = jdbc.queryForObject("SELECT COUNT(*) FROM SCHOOL_CLASSROOM_MEMBERS WHERE CLASSROOM_ID=? AND USER_SUBJECT=? AND MEMBER_ROLE='TEACHER'", Integer.class, classId, subject);
        if (assigned == null || assigned == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return jdbc.query("SELECT ID,CLASSROOM_ID,USER_SUBJECT,MEMBER_ROLE FROM SCHOOL_CLASSROOM_MEMBERS WHERE CLASSROOM_ID=? AND MEMBER_ROLE='LEARNER' ORDER BY CREATED_AT FETCH FIRST 500 ROWS ONLY",
                (r,n) -> new Member(r.getString(1),r.getString(2),r.getString(3),r.getString(4)), classId);
    }

    private void recordAudit(String action, String entityType, String entityId, String details) {
        if (audit == null) return;
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        audit.record(authentication == null ? null : authentication.getName(), action, entityType,
                entityId, "SUCCESS", null, details);
    }

    private String currentSubject(org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken authentication) {
        String subject = authentication == null ? null : authentication.getToken().getSubject();
        if (subject == null || subject.isBlank()) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        return subject;
    }

    private void validateId(String value) {
        try { UUID.fromString(value); } catch (IllegalArgumentException ex) { throw new ResponseStatusException(HttpStatus.NOT_FOUND); }
    }

    public record ChangeYearStatus(@NotBlank @Pattern(regexp="PLANNED|ACTIVE|CLOSED") String status) {}
    public record CreateYear(@NotBlank @Size(max=120) String title, @NotNull LocalDate startsOn, @NotNull LocalDate endsOn) {}
    public record CreateClass(@NotBlank @Size(max=120) String title, @NotBlank @Size(max=40) String gradeCode, @Min(1) @Max(1000) int capacity) {}
    public record AddMember(@NotBlank @Size(max=255) String userSubject, @NotBlank @Pattern(regexp="TEACHER|LEARNER") String role) {}
    public record AcademicYear(String id,String title,LocalDate startsOn,LocalDate endsOn,String status) {}
    public record Classroom(String id,String academicYearId,String title,String gradeCode,int capacity,int teacherCount,int learnerCount) {}
    public record Member(String id,String classroomId,String userSubject,String role) {}
}
