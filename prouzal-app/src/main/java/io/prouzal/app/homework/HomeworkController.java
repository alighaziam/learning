package io.prouzal.app.homework;

import io.prouzal.catalog.application.CourseCatalogService;
import io.prouzal.learning.application.EnrollmentAccessService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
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
public class HomeworkController {
    private final JdbcTemplate jdbc;
    private final CourseCatalogService courses;
    private final EnrollmentAccessService enrollments;

    public HomeworkController(JdbcTemplate jdbc, CourseCatalogService courses, EnrollmentAccessService enrollments) {
        this.jdbc = jdbc;
        this.courses = courses;
        this.enrollments = enrollments;
    }

    @PostMapping("/admin/courses/{courseId}/homework")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public Homework create(@PathVariable String courseId, @Valid @RequestBody CreateHomework request) {
        requireCourse(courseId);
        String id = UUID.randomUUID().toString();
        jdbc.update("INSERT INTO SCHOOL_HOMEWORK (ID,COURSE_ID,TITLE,DESCRIPTION,CREATED_AT) VALUES (?,?,?,?,SYSTIMESTAMP)", id, courseId, request.title().trim(), request.description().trim());
        return new Homework(id, courseId, request.title().trim(), request.description().trim(), null);
    }

    @GetMapping("/admin/courses/{courseId}/homework")
    @PreAuthorize("hasRole('ADMIN')")
    public List<Homework> adminList(@PathVariable String courseId) {
        requireCourse(courseId);
        return jdbc.query("SELECT ID,COURSE_ID,TITLE,DESCRIPTION FROM SCHOOL_HOMEWORK WHERE COURSE_ID=? ORDER BY CREATED_AT DESC FETCH FIRST 100 ROWS ONLY", (row, number) -> new Homework(row.getString(1), row.getString(2), row.getString(3), row.getString(4), null), courseId);
    }

    @GetMapping("/admin/homework/{homeworkId}/submissions")
    @PreAuthorize("hasRole('ADMIN')")
    public List<Submission> submissions(@PathVariable String homeworkId) {
        validateId(homeworkId);
        return jdbc.query("SELECT LEARNER_SUBJECT,ANSWER_TEXT FROM SCHOOL_HOMEWORK_SUBMISSIONS WHERE HOMEWORK_ID=? ORDER BY SUBMITTED_AT DESC FETCH FIRST 100 ROWS ONLY", (row, number) -> new Submission(row.getString(1), row.getString(2)), homeworkId);
    }

    @GetMapping("/me/courses/{courseId}/homework")
    public List<Homework> learnerList(@PathVariable String courseId, JwtAuthenticationToken authentication) {
        String subject = requireAccess(courseId, authentication);
        return jdbc.query("SELECT h.ID,h.COURSE_ID,h.TITLE,h.DESCRIPTION,s.ANSWER_TEXT FROM SCHOOL_HOMEWORK h LEFT JOIN SCHOOL_HOMEWORK_SUBMISSIONS s ON s.HOMEWORK_ID=h.ID AND s.LEARNER_SUBJECT=? WHERE h.COURSE_ID=? ORDER BY h.CREATED_AT DESC FETCH FIRST 100 ROWS ONLY", (row, number) -> new Homework(row.getString(1), row.getString(2), row.getString(3), row.getString(4), row.getString(5)), subject, courseId);
    }

    @PutMapping("/me/courses/{courseId}/homework/{homeworkId}/submission")
    @Transactional
    public Submission submit(@PathVariable String courseId, @PathVariable String homeworkId, @Valid @RequestBody SubmitHomework request, JwtAuthenticationToken authentication) {
        String subject = requireAccess(courseId, authentication);
        validateId(homeworkId);
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM SCHOOL_HOMEWORK WHERE ID=? AND COURSE_ID=?", Integer.class, homeworkId, courseId);
        if (count == null || count == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        String answer = request.answer().trim();
        jdbc.update("MERGE INTO SCHOOL_HOMEWORK_SUBMISSIONS target USING (SELECT ? HOMEWORK_ID, ? LEARNER_SUBJECT FROM DUAL) source ON (target.HOMEWORK_ID=source.HOMEWORK_ID AND target.LEARNER_SUBJECT=source.LEARNER_SUBJECT) WHEN MATCHED THEN UPDATE SET target.ANSWER_TEXT=?,target.SUBMITTED_AT=SYSTIMESTAMP WHEN NOT MATCHED THEN INSERT (ID,HOMEWORK_ID,LEARNER_SUBJECT,ANSWER_TEXT,SUBMITTED_AT) VALUES (?,source.HOMEWORK_ID,source.LEARNER_SUBJECT,?,SYSTIMESTAMP)", homeworkId, subject, answer, UUID.randomUUID().toString(), answer);
        return new Submission(subject, answer);
    }

    private String requireAccess(String courseId, JwtAuthenticationToken authentication) {
        requireCourse(courseId);
        String subject = authentication == null ? null : authentication.getToken().getSubject();
        if (subject == null || subject.isBlank() || !enrollments.canAccess(subject, courseId)) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return subject;
    }

    private void requireCourse(String courseId) {
        validateId(courseId);
        if (!courses.isPublished(courseId)) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }

    private void validateId(String value) {
        try { UUID.fromString(value); } catch (IllegalArgumentException exception) { throw new ResponseStatusException(HttpStatus.NOT_FOUND); }
    }

    public record CreateHomework(@NotBlank @Size(max=180) String title, @NotBlank @Size(max=2000) String description) {}
    public record SubmitHomework(@NotBlank @Size(max=4000) String answer) {}
    public record Homework(String id, String courseId, String title, String description, String answer) {}
    public record Submission(String learnerSubject, String answer) {}
}
