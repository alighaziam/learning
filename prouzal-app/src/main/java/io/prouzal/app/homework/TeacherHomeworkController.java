package io.prouzal.app.homework;

import io.prouzal.catalog.application.CourseCatalogService;
import io.prouzal.kernel.audit.AuditService;
import io.prouzal.notification.application.NotificationCommandService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;
import org.springframework.http.HttpStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/teacher")
@PreAuthorize("hasRole('TEACHER')")
public class TeacherHomeworkController {
    private final JdbcTemplate jdbc;
    private final CourseCatalogService courses;
    private final NotificationCommandService notifications;
    private static final Logger log = LoggerFactory.getLogger(TeacherHomeworkController.class);
    private final AuditService audit;
    private final TeacherHomeworkReadAuditRecorder readAudit;

    public TeacherHomeworkController(JdbcTemplate jdbc, CourseCatalogService courses,
            NotificationCommandService notifications, AuditService audit) {
        this(jdbc, courses, notifications, audit, null);
    }

    @Autowired
    public TeacherHomeworkController(JdbcTemplate jdbc, CourseCatalogService courses,
            NotificationCommandService notifications, AuditService audit,
            TeacherHomeworkReadAuditRecorder readAudit) {
        this.jdbc = jdbc;
        this.courses = courses;
        this.notifications = notifications;
        this.audit = audit;
        this.readAudit = readAudit;
    }

    @PostMapping("/courses/{courseId}/homework")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public HomeworkSummary createHomework(@PathVariable String courseId,
                                          @Valid @RequestBody CreateHomework request,
                                          JwtAuthenticationToken authentication) {
        validateId(courseId);
        String teacher = subject(authentication);
        if (!courses.isPublished(courseId) || !teachesCourse(teacher, courseId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        if (request.dueAt() != null && !request.dueAt().isAfter(Instant.now())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Due date must be in the future");
        }
        String id = UUID.randomUUID().toString();
        String title = request.title().trim();
        String description = request.description().trim();
        jdbc.update("INSERT INTO SCHOOL_HOMEWORK (ID,COURSE_ID,TITLE,DESCRIPTION,CREATED_AT,DUE_AT) VALUES (?,?,?,?,SYSTIMESTAMP,?)",
                id, courseId, title, description, request.dueAt() == null ? null : java.sql.Timestamp.from(request.dueAt()));
        List<String> learners = jdbc.queryForList("SELECT DISTINCT lm.USER_SUBJECT FROM SCHOOL_CLASSROOM_COURSES cc "
                + "JOIN SCHOOL_CLASSROOM_MEMBERS lm ON lm.CLASSROOM_ID=cc.CLASSROOM_ID "
                + "WHERE cc.COURSE_ID=? AND lm.MEMBER_ROLE='LEARNER'", String.class, courseId);
        for (String learner : learners) {
            String key = "homework-created:" + id + ":" + UUID.nameUUIDFromBytes((id + ":" + learner).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            notifications.requestInApp(learner, "homework.created", "تکلیف جدید: " + title,
                    "یک تکلیف جدید برای شما ثبت شده است.", key);
        }
        audit.record(teacher, "TEACHER_HOMEWORK_CREATED", "HOMEWORK", id,
                "SUCCESS", null, "courseId=" + courseId);
        return new HomeworkSummary(id, courseId, title, description, request.dueAt(), Instant.now());
    }
    @PostMapping("/classes/{classId}/courses/{courseId}/missions")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public HomeworkSummary createMission(@PathVariable String classId, @PathVariable String courseId, @Valid @RequestBody CreateMission request, JwtAuthenticationToken authentication) {
        validateId(classId); validateId(courseId); String teacher = subject(authentication);
        Integer allowed = jdbc.queryForObject("SELECT COUNT(*) FROM SCHOOL_CLASSROOM_COURSES cc JOIN SCHOOL_CLASSROOM_MEMBERS tm ON tm.CLASSROOM_ID=cc.CLASSROOM_ID WHERE cc.CLASSROOM_ID=? AND cc.COURSE_ID=? AND tm.USER_SUBJECT=? AND tm.MEMBER_ROLE='TEACHER'", Integer.class, classId, courseId, teacher);
        if (allowed == null || allowed == 0 || !courses.isPublished(courseId)) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        validateMission(request, classId);
        String id = UUID.randomUUID().toString(); String title = request.title().trim();
        String description = missionDescription(request);
        jdbc.update("INSERT INTO SCHOOL_HOMEWORK (ID,COURSE_ID,TITLE,DESCRIPTION,CREATED_AT,DUE_AT) VALUES (?,?,?,?,SYSTIMESTAMP,?)", id, courseId, title, description, request.dueAt() == null ? null : java.sql.Timestamp.from(request.dueAt()));
        jdbc.update("INSERT INTO SCHOOL_CLASS_MISSIONS (HOMEWORK_ID,CLASSROOM_ID,POINTS,TARGET_SUBJECT,MIN_PERCENT,CLOSE_AT_DUE) VALUES (?,?,?,?,?,?)", id, classId, request.points(), target(request), request.minPercent(), request.closeAtDue() ? 1 : 0);
        for (String learner : jdbc.queryForList("SELECT USER_SUBJECT FROM SCHOOL_CLASSROOM_MEMBERS WHERE CLASSROOM_ID=? AND MEMBER_ROLE='LEARNER' AND (? IS NULL OR USER_SUBJECT=?)", String.class, classId, target(request), target(request))) {
            notifications.requestInApp(learner, "homework.created", "مأموریت جدید: " + title, "یک مأموریت جدید برای کلاس شما ثبت شده است.", "mission:" + id + ":" + UUID.nameUUIDFromBytes((id + learner).getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        }
        audit.record(teacher, "TEACHER_CLASS_MISSION_CREATED", "CLASS_MISSION", id,
                "SUCCESS", null, "classroomId=" + classId + ";courseId=" + courseId);
        return new HomeworkSummary(id, courseId, title, description, request.dueAt(), Instant.now());
    }
    @GetMapping("/classes/{classId}/mission-learners")
    public List<String> missionLearners(@PathVariable String classId, JwtAuthenticationToken authentication) {
        requireClassTeacher(classId, subject(authentication));
        return jdbc.queryForList("SELECT USER_SUBJECT FROM SCHOOL_CLASSROOM_MEMBERS WHERE CLASSROOM_ID=? AND MEMBER_ROLE='LEARNER' ORDER BY USER_SUBJECT FETCH FIRST 500 ROWS ONLY", String.class, classId);
    }
    @GetMapping("/classes/{classId}/missions/{homeworkId}")
    public MissionDetails mission(@PathVariable String classId, @PathVariable String homeworkId, JwtAuthenticationToken authentication) {
        requireClassTeacher(classId, subject(authentication)); validateId(homeworkId);
        return jdbc.query("SELECT h.TITLE,h.DESCRIPTION,h.DUE_AT,m.POINTS,m.TARGET_SUBJECT,m.MIN_PERCENT,m.CLOSE_AT_DUE FROM SCHOOL_CLASS_MISSIONS m JOIN SCHOOL_HOMEWORK h ON h.ID=m.HOMEWORK_ID WHERE m.CLASSROOM_ID=? AND m.HOMEWORK_ID=?", (row,index) -> new MissionDetails(row.getString(1), row.getString(2).split("\\n\\nامتیاز مأموریت:",2)[0], row.getTimestamp(3)==null?null:row.getTimestamp(3).toInstant(), row.getInt(4), row.getString(5), row.getInt(6), row.getInt(7)==1), classId, homeworkId).stream().findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
    @PutMapping("/classes/{classId}/missions/{homeworkId}")
    @Transactional
    public void editMission(@PathVariable String classId, @PathVariable String homeworkId, @Valid @RequestBody CreateMission request, JwtAuthenticationToken authentication) {
        String teacher = subject(authentication);
        requireEditableMission(classId, homeworkId, teacher);
        validateMission(request, classId);
        jdbc.update("UPDATE SCHOOL_HOMEWORK SET TITLE=?,DESCRIPTION=?,DUE_AT=? WHERE ID=?", request.title().trim(), missionDescription(request), request.dueAt()==null?null:java.sql.Timestamp.from(request.dueAt()), homeworkId);
        jdbc.update("UPDATE SCHOOL_CLASS_MISSIONS SET POINTS=?,TARGET_SUBJECT=?,MIN_PERCENT=?,CLOSE_AT_DUE=? WHERE HOMEWORK_ID=?", request.points(), target(request), request.minPercent(), request.closeAtDue()?1:0, homeworkId);
        audit.record(teacher, "TEACHER_CLASS_MISSION_UPDATED", "CLASS_MISSION", homeworkId,
                "SUCCESS", null, "classroomId=" + classId);
    }
    @DeleteMapping("/classes/{classId}/missions/{homeworkId}")
    @Transactional
    public void deleteMission(@PathVariable String classId, @PathVariable String homeworkId, JwtAuthenticationToken authentication) {
        String teacher = subject(authentication);
        requireEditableMission(classId, homeworkId, teacher);
        jdbc.update("DELETE FROM SCHOOL_CLASS_MISSIONS WHERE HOMEWORK_ID=?", homeworkId);
        jdbc.update("DELETE FROM SCHOOL_HOMEWORK WHERE ID=?", homeworkId);
        audit.record(teacher, "TEACHER_CLASS_MISSION_DELETED", "CLASS_MISSION", homeworkId,
                "SUCCESS", null, "classroomId=" + classId);
    }
    private void requireClassTeacher(String classId, String teacher) {
        validateId(classId); Integer allowed=jdbc.queryForObject("SELECT COUNT(*) FROM SCHOOL_CLASSROOM_MEMBERS WHERE CLASSROOM_ID=? AND USER_SUBJECT=? AND MEMBER_ROLE='TEACHER'", Integer.class, classId, teacher);
        if (allowed==null || allowed==0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
    private void requireEditableMission(String classId, String homeworkId, String teacher) {
        requireClassTeacher(classId, teacher); validateId(homeworkId);
        List<String> rows=jdbc.query("SELECT h.ID FROM SCHOOL_HOMEWORK h JOIN SCHOOL_CLASS_MISSIONS m ON m.HOMEWORK_ID=h.ID JOIN SCHOOL_CLASSROOM_COURSES cc ON cc.CLASSROOM_ID=m.CLASSROOM_ID AND cc.COURSE_ID=h.COURSE_ID WHERE h.ID=? AND m.CLASSROOM_ID=? FOR UPDATE OF h.ID", (row,index)->row.getString(1), homeworkId, classId);
        if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        Integer used=jdbc.queryForObject("SELECT (SELECT COUNT(*) FROM SCHOOL_HOMEWORK_SUBMISSIONS WHERE HOMEWORK_ID=?)+(SELECT COUNT(*) FROM SCHOOL_HOMEWORK_ATTACHMENTS WHERE HOMEWORK_ID=?) FROM DUAL", Integer.class, homeworkId, homeworkId);
        if(used!=null && used>0)throw new ResponseStatusException(HttpStatus.CONFLICT,"Mission already has submissions or attachments");
    }
    private void validateMission(CreateMission request, String classId) {
        if(request.dueAt()!=null && !request.dueAt().isAfter(Instant.now()))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Deadline must be in the future");
        if(request.closeAtDue() && request.dueAt()==null)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Deadline is required");
        if(target(request)!=null){Integer exists=jdbc.queryForObject("SELECT COUNT(*) FROM SCHOOL_CLASSROOM_MEMBERS WHERE CLASSROOM_ID=? AND USER_SUBJECT=? AND MEMBER_ROLE='LEARNER'",Integer.class,classId,target(request));if(exists==null||exists==0)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Learner is not in this class");}
    }
    private String target(CreateMission request) { return request.targetSubject()==null||request.targetSubject().isBlank()?null:request.targetSubject().trim(); }
    private String missionDescription(CreateMission request) { return request.description().trim()+"\n\nامتیاز مأموریت: "+request.points()+"؛ حداقل نمره: "+request.minPercent()+" درصد"+(request.closeAtDue()?"؛ پس از مهلت بسته می‌شود":"؛ تحویل دیرهنگام مجاز است"); }
    @GetMapping("/classes/{classId}/courses/{courseId}/homework")
    public PageResult<HomeworkSummary> classHomework(@PathVariable String classId, @PathVariable String courseId, @RequestParam(defaultValue="0") int page, @RequestParam(defaultValue="20") int size, JwtAuthenticationToken authentication) {
        validateId(classId); validateId(courseId); validatePage(page, size); String teacher = subject(authentication);
        Integer allowed = jdbc.queryForObject("SELECT COUNT(*) FROM SCHOOL_CLASSROOM_COURSES cc JOIN SCHOOL_CLASSROOM_MEMBERS tm ON tm.CLASSROOM_ID=cc.CLASSROOM_ID WHERE cc.CLASSROOM_ID=? AND cc.COURSE_ID=? AND tm.USER_SUBJECT=? AND tm.MEMBER_ROLE='TEACHER'", Integer.class, classId, courseId, teacher);
        if (allowed == null || allowed == 0 || !courses.isPublished(courseId)) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        String filter = " FROM SCHOOL_HOMEWORK h WHERE h.COURSE_ID=? AND (NOT EXISTS (SELECT 1 FROM SCHOOL_CLASS_MISSIONS m WHERE m.HOMEWORK_ID=h.ID) OR EXISTS (SELECT 1 FROM SCHOOL_CLASS_MISSIONS m WHERE m.HOMEWORK_ID=h.ID AND m.CLASSROOM_ID=?))";
        Long total = jdbc.queryForObject("SELECT COUNT(*)" + filter, Long.class, courseId, classId);
        List<HomeworkSummary> items = jdbc.query("SELECT h.ID,h.COURSE_ID,h.TITLE,h.DESCRIPTION,h.DUE_AT,h.CREATED_AT" + filter + " ORDER BY h.CREATED_AT DESC,h.ID DESC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY", (row, index) -> new HomeworkSummary(row.getString(1), row.getString(2), row.getString(3), row.getString(4), row.getTimestamp(5) == null ? null : row.getTimestamp(5).toInstant(), row.getTimestamp(6).toInstant()), courseId, classId, (long) page * size, size);
        return new PageResult<>(items, page, size, total == null ? 0 : total);
    }
    @GetMapping("/courses/{courseId}/homework")
    public PageResult<HomeworkSummary> homework(@PathVariable String courseId, @RequestParam(defaultValue="0") int page, @RequestParam(defaultValue="20") int size, JwtAuthenticationToken authentication) {
        validateId(courseId);
        validatePage(page, size);
        String teacher = subject(authentication);
        if (!courses.isPublished(courseId) || !teachesCourse(teacher, courseId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        String visibility = " FROM SCHOOL_HOMEWORK h WHERE h.COURSE_ID=? AND (NOT EXISTS (SELECT 1 FROM SCHOOL_CLASS_MISSIONS m WHERE m.HOMEWORK_ID=h.ID) OR EXISTS (SELECT 1 FROM SCHOOL_CLASS_MISSIONS m JOIN SCHOOL_CLASSROOM_MEMBERS tm ON tm.CLASSROOM_ID=m.CLASSROOM_ID AND tm.USER_SUBJECT=? AND tm.MEMBER_ROLE='TEACHER' WHERE m.HOMEWORK_ID=h.ID))";
        Long total = jdbc.queryForObject("SELECT COUNT(*)" + visibility, Long.class, courseId, teacher);
        List<HomeworkSummary> items = jdbc.query("SELECT h.ID,h.COURSE_ID,h.TITLE,h.DESCRIPTION,h.DUE_AT,h.CREATED_AT" + visibility + " ORDER BY h.CREATED_AT DESC,h.ID DESC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY",
                (row, number) -> new HomeworkSummary(row.getString(1), row.getString(2), row.getString(3),
                        row.getString(4), row.getTimestamp(5) == null ? null : row.getTimestamp(5).toInstant(),
                        row.getTimestamp(6).toInstant()), courseId, teacher, (long) page * size, size);
        return new PageResult<>(items, page, size, total == null ? 0 : total);
    }

    @GetMapping("/homework/{homeworkId}/submissions")
    public PageResult<Submission> submissions(@PathVariable String homeworkId, @RequestParam String classId, @RequestParam(defaultValue="0") int page, @RequestParam(defaultValue="20") int size, JwtAuthenticationToken authentication) {
        validateId(homeworkId);
        validateId(classId);
        validatePage(page, size);
        String teacher = subject(authentication);
        String filter = " FROM SCHOOL_HOMEWORK_SUBMISSIONS s JOIN SCHOOL_HOMEWORK h ON h.ID=s.HOMEWORK_ID " +
                        "WHERE h.ID=? AND EXISTS (SELECT 1 FROM SCHOOL_CLASSROOM_COURSES cc JOIN SCHOOL_CLASSROOM_MEMBERS tm ON tm.CLASSROOM_ID=cc.CLASSROOM_ID " +
                        "JOIN SCHOOL_CLASSROOM_MEMBERS lm ON lm.CLASSROOM_ID=cc.CLASSROOM_ID WHERE cc.COURSE_ID=h.COURSE_ID AND cc.CLASSROOM_ID=? " +
                        "AND tm.USER_SUBJECT=? AND tm.MEMBER_ROLE='TEACHER' AND lm.USER_SUBJECT=s.LEARNER_SUBJECT AND lm.MEMBER_ROLE='LEARNER' AND (NOT EXISTS (SELECT 1 FROM SCHOOL_CLASS_MISSIONS m WHERE m.HOMEWORK_ID=h.ID) OR EXISTS (SELECT 1 FROM SCHOOL_CLASS_MISSIONS m WHERE m.HOMEWORK_ID=h.ID AND m.CLASSROOM_ID=cc.CLASSROOM_ID)))";
        Long total = jdbc.queryForObject("SELECT COUNT(*)" + filter, Long.class, homeworkId, classId, teacher);
        List<Submission> items = jdbc.query("SELECT s.ID,s.LEARNER_SUBJECT,s.ANSWER_TEXT,s.SUBMITTED_AT,s.SCORE,s.MAX_SCORE,s.FEEDBACK,s.REVIEWED_AT,s.REVIEWED_BY" + filter +
                        " ORDER BY s.SUBMITTED_AT DESC,s.ID DESC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY",
                (row, number) -> toSubmission(row), homeworkId, classId, teacher, (long) page * size, size);
        recordSubmissionsRead(teacher, homeworkId, classId, page, size, items.size());
        return new PageResult<>(items, page, size, total == null ? 0 : total);
    }

    @PutMapping("/homework/{homeworkId}/submissions/{submissionId}/review")
    @Transactional
    public Submission review(@PathVariable String homeworkId, @PathVariable String submissionId,
                             @Valid @RequestBody ReviewSubmission request, JwtAuthenticationToken authentication) {
        validateId(homeworkId);
        validateId(submissionId);
        if (request.score().compareTo(request.maxScore()) > 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Score cannot exceed maximum score");
        }
        String teacher = subject(authentication);
        int updated = jdbc.update("UPDATE SCHOOL_HOMEWORK_SUBMISSIONS s SET SCORE=?,MAX_SCORE=?,FEEDBACK=?,REVIEWED_AT=SYSTIMESTAMP,REVIEWED_BY=? " +
                        "WHERE s.ID=? AND s.HOMEWORK_ID=? AND EXISTS (SELECT 1 FROM SCHOOL_HOMEWORK h " +
                        "JOIN SCHOOL_CLASSROOM_COURSES cc ON cc.COURSE_ID=h.COURSE_ID " +
                        "JOIN SCHOOL_CLASSROOM_MEMBERS tm ON tm.CLASSROOM_ID=cc.CLASSROOM_ID " +
                        "JOIN SCHOOL_CLASSROOM_MEMBERS lm ON lm.CLASSROOM_ID=cc.CLASSROOM_ID " +
                        "WHERE h.ID=s.HOMEWORK_ID AND tm.USER_SUBJECT=? AND tm.MEMBER_ROLE='TEACHER' " +
                        "AND lm.USER_SUBJECT=s.LEARNER_SUBJECT AND lm.MEMBER_ROLE='LEARNER' AND (NOT EXISTS (SELECT 1 FROM SCHOOL_CLASS_MISSIONS m WHERE m.HOMEWORK_ID=h.ID) OR EXISTS (SELECT 1 FROM SCHOOL_CLASS_MISSIONS m WHERE m.HOMEWORK_ID=h.ID AND m.CLASSROOM_ID=cc.CLASSROOM_ID)))",
                request.score(), request.maxScore(), request.feedback() == null ? null : request.feedback().trim(),
                teacher, submissionId, homeworkId, teacher);
        if (updated == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        audit.record(teacher, "TEACHER_HOMEWORK_SUBMISSION_REVIEWED", "HOMEWORK_SUBMISSION", submissionId,
                "SUCCESS", null, "homeworkId=" + homeworkId);
        return jdbc.queryForObject("SELECT ID,LEARNER_SUBJECT,ANSWER_TEXT,SUBMITTED_AT,SCORE,MAX_SCORE,FEEDBACK,REVIEWED_AT,REVIEWED_BY FROM SCHOOL_HOMEWORK_SUBMISSIONS WHERE ID=?",
                (row, number) -> toSubmission(row), submissionId);
    }

    private void recordSubmissionsRead(String teacher, String homeworkId, String classId,
                                       int page, int size, int itemCount) {
        if (readAudit == null) return;
        try {
            readAudit.recordSubmissionsRead(teacher, homeworkId, classId, page, size, itemCount);
        } catch (RuntimeException exception) {
            log.error("Unable to persist teacher homework submission read audit event", exception);
        }
    }

    private void validatePage(int page, int size) {
        if (page < 0 || size < 1 || size > 100) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid page or size");
    }

    private boolean teachesCourse(String teacher, String courseId) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM SCHOOL_CLASSROOM_COURSES cc JOIN SCHOOL_CLASSROOM_MEMBERS tm ON tm.CLASSROOM_ID=cc.CLASSROOM_ID WHERE cc.COURSE_ID=? AND tm.USER_SUBJECT=? AND tm.MEMBER_ROLE='TEACHER'",
                Integer.class, courseId, teacher);
        return count != null && count > 0;
    }

    private String subject(JwtAuthenticationToken authentication) {
        String value = authentication == null ? null : authentication.getToken().getSubject();
        if (value == null || value.isBlank()) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        return value;
    }

    private void validateId(String value) {
        try { UUID.fromString(value); } catch (IllegalArgumentException ex) { throw new ResponseStatusException(HttpStatus.NOT_FOUND); }
    }

    private Submission toSubmission(java.sql.ResultSet row) throws java.sql.SQLException {
        return new Submission(row.getString(1), row.getString(2), row.getString(3), row.getTimestamp(4).toInstant(),
                row.getBigDecimal(5), row.getBigDecimal(6), row.getString(7),
                row.getTimestamp(8) == null ? null : row.getTimestamp(8).toInstant(), row.getString(9));
    }

    public record CreateHomework(@NotBlank @Size(max=180) String title,
                                 @NotBlank @Size(max=2000) String description,
                                 Instant dueAt) {}
    public record CreateMission(@NotBlank @Size(max=180) String title, @NotBlank @Size(max=1900) String description, Instant dueAt, @Min(1) @Max(1000) int points, @Size(max=255) String targetSubject, @Min(0) @Max(100) int minPercent, boolean closeAtDue) {}
    public record MissionDetails(String title,String description,Instant dueAt,int points,String targetSubject,int minPercent,boolean closeAtDue) {}
    public record ReviewSubmission(@NotNull @DecimalMin("0.00") @Digits(integer=6, fraction=2) BigDecimal score,
                                   @NotNull @DecimalMin("0.01") @Digits(integer=6, fraction=2) BigDecimal maxScore,
                                   @Size(max=2000) String feedback) {}
    public record HomeworkSummary(String id, String courseId, String title, String description, Instant dueAt, Instant createdAt) {}
    public record PageResult<T>(List<T> items, int page, int size, long totalElements) {}
    public record Submission(String id, String learnerSubject, String answer, Instant submittedAt, BigDecimal score,
                             BigDecimal maxScore, String feedback, Instant reviewedAt, String reviewedBy) {}
}
