package io.prouzal.app.academic;

import io.prouzal.catalog.api.dto.CourseResponse;
import io.prouzal.catalog.application.CourseCatalogService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class ClassCourseController {
    private final JdbcTemplate jdbc;
    private final CourseCatalogService courses;

    public ClassCourseController(JdbcTemplate jdbc, CourseCatalogService courses) {
        this.jdbc = jdbc;
        this.courses = courses;
    }

    @GetMapping("/admin/classes/{classId}/courses")
    @PreAuthorize("hasRole('ADMIN')")
    public List<ClassCourse> adminCourses(@PathVariable String classId) {
        validateId(classId);
        requireClass(classId);
        return jdbc.query("SELECT COURSE_ID FROM SCHOOL_CLASSROOM_COURSES WHERE CLASSROOM_ID=? ORDER BY CREATED_AT",
                (row, number) -> toClassCourse(courses.get(row.getString(1))), classId);
    }

    @PostMapping("/admin/classes/{classId}/courses")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public ClassCourse assignCourse(@PathVariable String classId, @Valid @RequestBody AssignCourse request,
                                    JwtAuthenticationToken authentication) {
        validateId(classId);
        requireClass(classId);
        validateId(request.courseId());
        CourseResponse course = requirePublishedCourse(request.courseId());
        String assignedBy = subject(authentication);
        try {
            jdbc.update("INSERT INTO SCHOOL_CLASSROOM_COURSES (CLASSROOM_ID,COURSE_ID,ASSIGNED_BY,CREATED_AT) VALUES (?,?,?,SYSTIMESTAMP)",
                    classId, course.id(), assignedBy);
            jdbc.update("""
                    INSERT INTO SCHOOL_CLASSROOM_OFFERINGS
                        (ID,CLASSROOM_ID,COURSE_ID,STATUS,STARTED_AT,CREATED_BY,CREATED_AT)
                    VALUES (?,?,?,'ACTIVE',SYSTIMESTAMP,?,SYSTIMESTAMP)
                    """, UUID.randomUUID().toString(), classId, course.id(), assignedBy);
        } catch (org.springframework.dao.DuplicateKeyException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Course is already assigned to this classroom");
        }
        return toClassCourse(course);
    }

    @DeleteMapping("/admin/classes/{classId}/courses/{courseId}")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void removeCourse(@PathVariable String classId, @PathVariable String courseId,
                             JwtAuthenticationToken authentication) {
        validateId(classId);
        validateId(courseId);
        String closedBy = subject(authentication);
        int removed = jdbc.update("DELETE FROM SCHOOL_CLASSROOM_COURSES WHERE CLASSROOM_ID=? AND COURSE_ID=?", classId, courseId);
        if (removed == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        // Close the offering first. Assignment creation locks this row and can no longer
        // race with course removal to leave an active teacher on a closed offering.
        jdbc.update("""
                UPDATE SCHOOL_CLASSROOM_OFFERINGS
                   SET STATUS='CLOSED', ENDED_AT=SYSTIMESTAMP, CLOSED_BY=?
                 WHERE CLASSROOM_ID=? AND COURSE_ID=? AND STATUS='ACTIVE'
                """, closedBy, classId, courseId);
        jdbc.update("""
                UPDATE SCHOOL_CLASSROOM_OFFERING_TEACHERS
                   SET ENDED_AT=SYSTIMESTAMP
                 WHERE ENDED_AT IS NULL
                   AND OFFERING_ID IN (SELECT ID FROM SCHOOL_CLASSROOM_OFFERINGS
                                        WHERE CLASSROOM_ID=? AND COURSE_ID=? AND STATUS='CLOSED')
                """, classId, courseId);
    }

    @GetMapping("/teacher/classes/{classId}/courses")
    @PreAuthorize("hasRole('TEACHER')")
    public List<ClassCourse> teacherCourses(@PathVariable String classId, JwtAuthenticationToken authentication) {
        validateId(classId);
        String teacher = subject(authentication);
        Integer assigned = jdbc.queryForObject(
                "SELECT COUNT(*) FROM SCHOOL_CLASSROOM_MEMBERS WHERE CLASSROOM_ID=? AND USER_SUBJECT=? AND MEMBER_ROLE='TEACHER'",
                Integer.class, classId, teacher);
        if (assigned == null || assigned == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return jdbc.query("SELECT COURSE_ID FROM SCHOOL_CLASSROOM_COURSES WHERE CLASSROOM_ID=? ORDER BY CREATED_AT",
                (row, number) -> toClassCourse(courses.get(row.getString(1))), classId);
    }

    private CourseResponse requirePublishedCourse(String courseId) {
        CourseResponse course = courses.get(courseId);
        if (!courses.isPublished(courseId)) throw new ResponseStatusException(HttpStatus.CONFLICT, "Only published courses can be assigned to a classroom");
        return course;
    }

    private void requireClass(String classId) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM SCHOOL_CLASSROOMS WHERE ID=?", Integer.class, classId);
        if (count == null || count == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }

    private String subject(JwtAuthenticationToken authentication) {
        String value = authentication == null ? null : authentication.getToken().getSubject();
        if (value == null || value.isBlank()) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        return value;
    }

    private ClassCourse toClassCourse(CourseResponse course) {
        return new ClassCourse(course.id(), course.title(), course.slug(), course.status().name());
    }

    private void validateId(String value) {
        try { UUID.fromString(value); } catch (IllegalArgumentException ex) { throw new ResponseStatusException(HttpStatus.NOT_FOUND); }
    }

    public record AssignCourse(@NotBlank String courseId) {}
    public record ClassCourse(String courseId, String title, String slug, String status) {}
}
