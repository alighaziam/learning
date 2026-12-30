package io.prouzal.app.homework;

import io.prouzal.learning.application.EnrollmentAccessService;
import org.springframework.http.HttpStatus;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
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
public class SharedStudentLessonController {
    private final JdbcTemplate jdbc;
    private final EnrollmentAccessService enrollments;

    public SharedStudentLessonController(JdbcTemplate jdbc, EnrollmentAccessService enrollments) {
        this.jdbc = jdbc;
        this.enrollments = enrollments;
    }

    @PutMapping("/teacher/classes/{classId}/student-lessons/{submissionId}")
    @PreAuthorize("hasRole('TEACHER')")
    @Transactional
    public void publish(@PathVariable String classId, @PathVariable String submissionId, @RequestParam(defaultValue="false") boolean permissionConfirmed, JwtAuthenticationToken authentication) {
        validateId(classId); validateId(submissionId);
        if(!permissionConfirmed)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Publication permission must be confirmed");
        String teacher = subject(authentication);
        jdbc.query("SELECT ID FROM SCHOOL_HOMEWORK_SUBMISSIONS WHERE ID=? FOR UPDATE", (row, number) -> row.getString(1), submissionId);
        Integer allowed = jdbc.queryForObject("SELECT COUNT(*) FROM SCHOOL_HOMEWORK_SUBMISSIONS s JOIN SCHOOL_HOMEWORK h ON h.ID=s.HOMEWORK_ID JOIN SCHOOL_CLASSROOM_COURSES cc ON cc.COURSE_ID=h.COURSE_ID AND cc.CLASSROOM_ID=? JOIN SCHOOL_CLASSROOM_MEMBERS tm ON tm.CLASSROOM_ID=cc.CLASSROOM_ID AND tm.USER_SUBJECT=? AND tm.MEMBER_ROLE='TEACHER' JOIN SCHOOL_CLASSROOM_MEMBERS lm ON lm.CLASSROOM_ID=cc.CLASSROOM_ID AND lm.USER_SUBJECT=s.LEARNER_SUBJECT AND lm.MEMBER_ROLE='LEARNER' WHERE s.ID=? AND s.REVIEWED_AT IS NOT NULL AND (NOT EXISTS (SELECT 1 FROM SCHOOL_CLASS_MISSIONS m WHERE m.HOMEWORK_ID=h.ID) OR EXISTS (SELECT 1 FROM SCHOOL_CLASS_MISSIONS m WHERE m.HOMEWORK_ID=h.ID AND m.CLASSROOM_ID=cc.CLASSROOM_ID))",
                Integer.class, classId, teacher, submissionId);
        if (allowed == null || allowed == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        jdbc.update("MERGE INTO SCHOOL_SHARED_STUDENT_LESSONS target USING (SELECT ? SUBMISSION_ID, ? CLASSROOM_ID FROM DUAL) source ON (target.SUBMISSION_ID=source.SUBMISSION_ID AND target.CLASSROOM_ID=source.CLASSROOM_ID) WHEN MATCHED THEN UPDATE SET target.PUBLISHED_BY=?,target.PUBLISHED_AT=SYSTIMESTAMP,target.PERMISSION_ATTESTED_AT=SYSTIMESTAMP WHEN NOT MATCHED THEN INSERT (SUBMISSION_ID,CLASSROOM_ID,PUBLISHED_BY,PUBLISHED_AT,PERMISSION_ATTESTED_AT) VALUES (source.SUBMISSION_ID,source.CLASSROOM_ID,?,SYSTIMESTAMP,SYSTIMESTAMP)", submissionId, classId, teacher, teacher);
    }

    @DeleteMapping("/teacher/classes/{classId}/student-lessons/{submissionId}")
    @PreAuthorize("hasRole('TEACHER')")
    @Transactional
    public void unpublish(@PathVariable String classId, @PathVariable String submissionId, JwtAuthenticationToken authentication) {
        validateId(classId); validateId(submissionId);
        int count = jdbc.update("DELETE FROM SCHOOL_SHARED_STUDENT_LESSONS p WHERE p.CLASSROOM_ID=? AND p.SUBMISSION_ID=? AND EXISTS (SELECT 1 FROM SCHOOL_CLASSROOM_MEMBERS m WHERE m.CLASSROOM_ID=p.CLASSROOM_ID AND m.USER_SUBJECT=? AND m.MEMBER_ROLE='TEACHER')", classId, submissionId, subject(authentication));
        if (count == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }

    @GetMapping("/me/courses/{courseId}/student-lessons")
    @PreAuthorize("hasRole('LEARNER')")
    public List<SharedLesson> list(@PathVariable String courseId, JwtAuthenticationToken authentication) {
        validateId(courseId);
        String learner = subject(authentication);
        if (!enrollments.canAccess(learner, courseId)) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return jdbc.query("SELECT DISTINCT s.ID,h.TITLE,s.ANSWER_TEXT,CASE WHEN EXISTS (SELECT 1 FROM SCHOOL_HOMEWORK_ATTACHMENTS a WHERE a.HOMEWORK_ID=s.HOMEWORK_ID AND a.LEARNER_SUBJECT=s.LEARNER_SUBJECT AND a.CONTENT_TYPE='video/webm') THEN 1 ELSE 0 END FROM SCHOOL_SHARED_STUDENT_LESSONS p JOIN SCHOOL_HOMEWORK_SUBMISSIONS s ON s.ID=p.SUBMISSION_ID JOIN SCHOOL_HOMEWORK h ON h.ID=s.HOMEWORK_ID JOIN SCHOOL_CLASSROOM_COURSES cc ON cc.CLASSROOM_ID=p.CLASSROOM_ID AND cc.COURSE_ID=h.COURSE_ID JOIN SCHOOL_CLASSROOM_MEMBERS viewer ON viewer.CLASSROOM_ID=p.CLASSROOM_ID AND viewer.USER_SUBJECT=? AND viewer.MEMBER_ROLE='LEARNER' JOIN SCHOOL_CLASSROOM_MEMBERS author ON author.CLASSROOM_ID=p.CLASSROOM_ID AND author.USER_SUBJECT=s.LEARNER_SUBJECT AND author.MEMBER_ROLE='LEARNER' WHERE h.COURSE_ID=? AND s.REVIEWED_AT IS NOT NULL FETCH FIRST 100 ROWS ONLY",
                (row, number) -> new SharedLesson(row.getString(1), row.getString(2), row.getString(3), row.getInt(4) == 1), learner, courseId);
    }

    @GetMapping("/me/courses/{courseId}/student-lessons/{submissionId}/video")
    @PreAuthorize("hasRole('LEARNER')")
    public ResponseEntity<byte[]> video(@PathVariable String courseId, @PathVariable String submissionId, JwtAuthenticationToken authentication) {
        validateId(courseId); validateId(submissionId);
        String learner = subject(authentication);
        if (!enrollments.canAccess(learner, courseId)) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        List<byte[]> videos = jdbc.query("SELECT a.FILE_CONTENT FROM SCHOOL_SHARED_STUDENT_LESSONS p JOIN SCHOOL_HOMEWORK_SUBMISSIONS s ON s.ID=p.SUBMISSION_ID JOIN SCHOOL_HOMEWORK h ON h.ID=s.HOMEWORK_ID JOIN SCHOOL_HOMEWORK_ATTACHMENTS a ON a.HOMEWORK_ID=s.HOMEWORK_ID AND a.LEARNER_SUBJECT=s.LEARNER_SUBJECT AND a.CONTENT_TYPE='video/webm' JOIN SCHOOL_CLASSROOM_COURSES cc ON cc.CLASSROOM_ID=p.CLASSROOM_ID AND cc.COURSE_ID=h.COURSE_ID JOIN SCHOOL_CLASSROOM_MEMBERS viewer ON viewer.CLASSROOM_ID=p.CLASSROOM_ID AND viewer.USER_SUBJECT=? AND viewer.MEMBER_ROLE='LEARNER' JOIN SCHOOL_CLASSROOM_MEMBERS author ON author.CLASSROOM_ID=p.CLASSROOM_ID AND author.USER_SUBJECT=s.LEARNER_SUBJECT AND author.MEMBER_ROLE='LEARNER' WHERE h.COURSE_ID=? AND s.ID=? AND s.REVIEWED_AT IS NOT NULL FETCH FIRST 1 ROWS ONLY", (row, number) -> row.getBytes(1), learner, courseId, submissionId);
        if (videos.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType("video/webm")).cacheControl(CacheControl.noStore()).header("X-Content-Type-Options", "nosniff").body(videos.getFirst());
    }

    private String subject(JwtAuthenticationToken authentication) {
        String value = authentication == null ? null : authentication.getToken().getSubject();
        if (value == null || value.isBlank()) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        return value;
    }

    private void validateId(String value) {
        try { UUID.fromString(value); } catch (IllegalArgumentException exception) { throw new ResponseStatusException(HttpStatus.NOT_FOUND); }
    }

    public record SharedLesson(String id, String title, String content, boolean hasVideo) {}
}
