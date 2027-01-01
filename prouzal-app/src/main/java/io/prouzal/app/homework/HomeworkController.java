package io.prouzal.app.homework;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.prouzal.catalog.application.CourseCatalogService;
import io.prouzal.learning.application.EnrollmentAccessService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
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
        if (request.dueAt() != null && !request.dueAt().isAfter(Instant.now())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Due date must be in the future");
        }
        String id = UUID.randomUUID().toString();
        jdbc.update("INSERT INTO SCHOOL_HOMEWORK (ID,COURSE_ID,TITLE,DESCRIPTION,CREATED_AT,DUE_AT) VALUES (?,?,?,?,SYSTIMESTAMP,?)",
                id, courseId, request.title().trim(), request.description().trim(), request.dueAt() == null ? null : Timestamp.from(request.dueAt()));
        return new Homework(id, courseId, request.title().trim(), request.description().trim(), request.dueAt(), null, null, null, null, null);
    }

    @GetMapping("/admin/courses/{courseId}/homework")
    @PreAuthorize("hasRole('ADMIN')")
    public List<Homework> adminList(@PathVariable String courseId) {
        requireCourse(courseId);
        return jdbc.query("SELECT ID,COURSE_ID,TITLE,DESCRIPTION,DUE_AT FROM SCHOOL_HOMEWORK WHERE COURSE_ID=? ORDER BY CREATED_AT DESC FETCH FIRST 100 ROWS ONLY",
                (row, number) -> new Homework(row.getString(1), row.getString(2), row.getString(3), row.getString(4),
                        row.getTimestamp(5) == null ? null : row.getTimestamp(5).toInstant(), null, null, null, null, null), courseId);
    }

    @GetMapping("/admin/homework/{homeworkId}/submissions")
    @PreAuthorize("hasRole('ADMIN')")
    public List<Submission> submissions(@PathVariable String homeworkId) {
        validateId(homeworkId);
        return jdbc.query("SELECT ID,LEARNER_SUBJECT,ANSWER_TEXT,SUBMITTED_AT,SCORE,MAX_SCORE,FEEDBACK,REVIEWED_AT,REVIEWED_BY FROM SCHOOL_HOMEWORK_SUBMISSIONS WHERE HOMEWORK_ID=? ORDER BY SUBMITTED_AT DESC FETCH FIRST 100 ROWS ONLY",
                (row, number) -> new Submission(row.getString(1), row.getString(2), row.getString(3), row.getTimestamp(4).toInstant(),
                        row.getBigDecimal(5), row.getBigDecimal(6), row.getString(7),
                        row.getTimestamp(8) == null ? null : row.getTimestamp(8).toInstant(), row.getString(9)), homeworkId);
    }

    @PutMapping("/admin/homework/{homeworkId}/submissions/{submissionId}/review")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public Submission review(@PathVariable String homeworkId, @PathVariable String submissionId,
                             @Valid @RequestBody ReviewSubmission request, JwtAuthenticationToken authentication) {
        validateId(homeworkId);
        validateId(submissionId);
        if (request.score().compareTo(request.maxScore()) > 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Score cannot exceed maximum score");
        }
        String reviewer = authentication == null ? null : authentication.getToken().getSubject();
        if (reviewer == null || reviewer.isBlank()) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        int updated = jdbc.update("UPDATE SCHOOL_HOMEWORK_SUBMISSIONS SET SCORE=?,MAX_SCORE=?,FEEDBACK=?,REVIEWED_AT=SYSTIMESTAMP,REVIEWED_BY=? WHERE ID=? AND HOMEWORK_ID=?",
                request.score(), request.maxScore(), request.feedback() == null ? null : request.feedback().trim(), reviewer, submissionId, homeworkId);
        if (updated == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return jdbc.queryForObject("SELECT ID,LEARNER_SUBJECT,ANSWER_TEXT,SUBMITTED_AT,SCORE,MAX_SCORE,FEEDBACK,REVIEWED_AT,REVIEWED_BY FROM SCHOOL_HOMEWORK_SUBMISSIONS WHERE ID=?",
                (row, number) -> new Submission(row.getString(1), row.getString(2), row.getString(3), row.getTimestamp(4).toInstant(),
                        row.getBigDecimal(5), row.getBigDecimal(6), row.getString(7), row.getTimestamp(8).toInstant(), row.getString(9)), submissionId);
    }

    @GetMapping("/me/courses/{courseId}/homework")
    @PreAuthorize("hasRole('LEARNER')")
    public List<Homework> learnerList(@PathVariable String courseId, JwtAuthenticationToken authentication) {
        String subject = requireAccess(courseId, authentication);
        return jdbc.query("SELECT h.ID,h.COURSE_ID,h.TITLE,h.DESCRIPTION,h.DUE_AT,s.ANSWER_TEXT,s.SCORE,s.MAX_SCORE,s.FEEDBACK,s.REVIEWED_AT FROM SCHOOL_HOMEWORK h LEFT JOIN SCHOOL_HOMEWORK_SUBMISSIONS s ON s.HOMEWORK_ID=h.ID AND s.LEARNER_SUBJECT=? WHERE h.COURSE_ID=? AND (NOT EXISTS (SELECT 1 FROM SCHOOL_CLASS_MISSIONS m WHERE m.HOMEWORK_ID=h.ID) OR EXISTS (SELECT 1 FROM SCHOOL_CLASS_MISSIONS m JOIN SCHOOL_CLASSROOM_MEMBERS lm ON lm.CLASSROOM_ID=m.CLASSROOM_ID AND lm.USER_SUBJECT=? AND lm.MEMBER_ROLE='LEARNER' WHERE m.HOMEWORK_ID=h.ID AND (m.TARGET_SUBJECT IS NULL OR m.TARGET_SUBJECT=lm.USER_SUBJECT))) ORDER BY h.CREATED_AT DESC FETCH FIRST 100 ROWS ONLY",
                (row, number) -> new Homework(row.getString(1), row.getString(2), row.getString(3), row.getString(4),
                        row.getTimestamp(5) == null ? null : row.getTimestamp(5).toInstant(), row.getString(6), row.getBigDecimal(7), row.getBigDecimal(8), row.getString(9), row.getTimestamp(10) == null ? null : row.getTimestamp(10).toInstant()), subject, courseId, subject);
    }

    @PutMapping("/me/courses/{courseId}/homework/{homeworkId}/submission")
    @PreAuthorize("hasRole('LEARNER')")
    @Transactional
    public Submission submit(@PathVariable String courseId, @PathVariable String homeworkId, @Valid @RequestBody SubmitHomework request, JwtAuthenticationToken authentication) {
        String subject = requireAccess(courseId, authentication);
        validateId(homeworkId);
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM SCHOOL_HOMEWORK WHERE ID=? AND COURSE_ID=?", Integer.class, homeworkId, courseId);
        if (count == null || count == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        MissionAccess.requireOpen(jdbc, homeworkId);
        MissionAccess.requireLearner(jdbc, homeworkId, subject);
        String answer = request.answer().trim();
        jdbc.query("SELECT ID FROM SCHOOL_HOMEWORK_SUBMISSIONS WHERE HOMEWORK_ID=? AND LEARNER_SUBJECT=? FOR UPDATE", (row, number) -> row.getString(1), homeworkId, subject);
        jdbc.update("DELETE FROM SCHOOL_SHARED_STUDENT_LESSONS WHERE SUBMISSION_ID IN (SELECT ID FROM SCHOOL_HOMEWORK_SUBMISSIONS WHERE HOMEWORK_ID=? AND LEARNER_SUBJECT=?)", homeworkId, subject);
        jdbc.update("MERGE INTO SCHOOL_HOMEWORK_SUBMISSIONS target USING (SELECT ? HOMEWORK_ID, ? LEARNER_SUBJECT FROM DUAL) source ON (target.HOMEWORK_ID=source.HOMEWORK_ID AND target.LEARNER_SUBJECT=source.LEARNER_SUBJECT) WHEN MATCHED THEN UPDATE SET target.ANSWER_TEXT=?,target.SUBMITTED_AT=SYSTIMESTAMP,target.SCORE=NULL,target.MAX_SCORE=NULL,target.FEEDBACK=NULL,target.REVIEWED_AT=NULL,target.REVIEWED_BY=NULL WHEN NOT MATCHED THEN INSERT (ID,HOMEWORK_ID,LEARNER_SUBJECT,ANSWER_TEXT,SUBMITTED_AT) VALUES (?,source.HOMEWORK_ID,source.LEARNER_SUBJECT,?,SYSTIMESTAMP)",
                homeworkId, subject, answer, UUID.randomUUID().toString(), answer);
        return jdbc.queryForObject("SELECT ID,LEARNER_SUBJECT,ANSWER_TEXT,SUBMITTED_AT,SCORE,MAX_SCORE,FEEDBACK,REVIEWED_AT,REVIEWED_BY FROM SCHOOL_HOMEWORK_SUBMISSIONS WHERE HOMEWORK_ID=? AND LEARNER_SUBJECT=?",
                (row, number) -> new Submission(row.getString(1), row.getString(2), row.getString(3), row.getTimestamp(4).toInstant(),
                        row.getBigDecimal(5), row.getBigDecimal(6), row.getString(7),
                        row.getTimestamp(8) == null ? null : row.getTimestamp(8).toInstant(), row.getString(9)), homeworkId, subject);
    }

    @PostMapping("/me/courses/{courseId}/homework/{homeworkId}/studio-submission")
    @PreAuthorize("hasRole('LEARNER')")
    @Transactional
    public void submitStudioLesson(@PathVariable String courseId, @PathVariable String homeworkId,
                                   @Valid @RequestBody StudioLesson request, JwtAuthenticationToken authentication) {
        String learner = requireAccess(courseId, authentication);
        validateId(homeworkId);
        Integer exists = jdbc.queryForObject("SELECT COUNT(*) FROM SCHOOL_HOMEWORK WHERE ID=? AND COURSE_ID=?", Integer.class, homeworkId, courseId);
        if (exists == null || exists == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        MissionAccess.requireOpen(jdbc, homeworkId);
        MissionAccess.requireLearner(jdbc, homeworkId, learner);
        String answer = "عنوان: " + request.title().trim() + "\n\nسناریو: " + request.scenario().trim() + "\n\nپرسش: " + request.question().trim() + "\n\nپاسخ درست: " + request.correct().trim() + "\n\nگزینه دیگر: " + request.wrong().trim();
        if (request.correct().trim().equals(request.wrong().trim())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        if(request.extraQuestions()!=null && !request.extraQuestions().isEmpty()) {
            if(request.extraQuestions().stream().anyMatch(question -> question.correct().trim().equals(question.wrong().trim())))throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
            try { answer += "\n\nپرسش‌های بیشتر: " + new ObjectMapper().writeValueAsString(request.extraQuestions()); }
            catch(JsonProcessingException exception) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST); }
        }
        if(answer.length()>4000)throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        Integer previous = jdbc.queryForObject("SELECT COUNT(*) FROM SCHOOL_HOMEWORK_SUBMISSIONS WHERE HOMEWORK_ID=? AND LEARNER_SUBJECT=?", Integer.class, homeworkId, learner);
        if (previous != null && previous > 0) throw new ResponseStatusException(HttpStatus.CONFLICT, "Submission already exists");
        jdbc.update("INSERT INTO SCHOOL_HOMEWORK_SUBMISSIONS (ID,HOMEWORK_ID,LEARNER_SUBJECT,ANSWER_TEXT,SUBMITTED_AT) VALUES (?,?,?,?,SYSTIMESTAMP)", UUID.randomUUID().toString(), homeworkId, learner, answer);
        Integer skills = jdbc.queryForObject("SELECT COUNT(*) FROM SCHOOL_TEACHER_JOURNEY_PROGRESS WHERE USER_SUBJECT=? AND STEP_CODE IN ('goal','simple','example','question')", Integer.class, learner);
        if (skills != null && skills == 4) {
            jdbc.update("MERGE INTO SCHOOL_TEACHER_JOURNEY_PROGRESS target USING (SELECT ? USER_SUBJECT, 'lesson' STEP_CODE FROM DUAL) source ON (target.USER_SUBJECT=source.USER_SUBJECT AND target.STEP_CODE=source.STEP_CODE) WHEN NOT MATCHED THEN INSERT (USER_SUBJECT,STEP_CODE,COMPLETED_AT) VALUES (source.USER_SUBJECT,source.STEP_CODE,SYSTIMESTAMP)", learner);
        }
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

    public record CreateHomework(@NotBlank @Size(max=180) String title, @NotBlank @Size(max=2000) String description, Instant dueAt) {}
    public record SubmitHomework(@NotBlank @Size(max=4000) String answer) {}
    public record StudioLesson(@NotBlank @Size(max=100) String title, @NotBlank @Size(max=3000) String scenario,
                               @NotBlank @Size(max=200) String question, @NotBlank @Size(max=120) String correct,
                               @NotBlank @Size(max=120) String wrong, @Size(max=4) List<@Valid @NotNull QuizQuestion> extraQuestions) {}
    public record QuizQuestion(@NotBlank @Size(max=200) String question, @NotBlank @Size(max=120) String correct, @NotBlank @Size(max=120) String wrong) {}
    public record ReviewSubmission(@NotNull @DecimalMin("0.00") @Digits(integer=6, fraction=2) BigDecimal score,
                                   @NotNull @DecimalMin("0.01") @Digits(integer=6, fraction=2) BigDecimal maxScore,
                                   @Size(max=2000) String feedback) {}
    public record Homework(String id, String courseId, String title, String description, Instant dueAt, String answer, BigDecimal score, BigDecimal maxScore, String feedback, Instant reviewedAt) {}
    public record Submission(String id, String learnerSubject, String answer, Instant submittedAt, BigDecimal score,
                             BigDecimal maxScore, String feedback, Instant reviewedAt, String reviewedBy) {}
}
