package io.prouzal.app.homework;

import io.prouzal.learning.application.EnrollmentAccessService;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class TeacherStudioVideoController {
    private final JdbcTemplate jdbc;
    private final EnrollmentAccessService enrollments;
    public TeacherStudioVideoController(JdbcTemplate jdbc, EnrollmentAccessService enrollments) { this.jdbc = jdbc; this.enrollments = enrollments; }

    @PostMapping(value="/teacher/classes/{classId}/studio-videos", consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('TEACHER')")
    @Transactional
    public void publish(@PathVariable String classId, @RequestParam String courseId, @RequestParam String title,
                        @RequestParam String scenario, @RequestParam(defaultValue="false") boolean permissionConfirmed, @RequestPart("file") MultipartFile file, JwtAuthenticationToken authentication) throws IOException {
        validateId(classId); validateId(courseId);
        String teacher = subject(authentication);
        Integer allowed = jdbc.queryForObject("SELECT COUNT(*) FROM SCHOOL_CLASSROOM_COURSES cc JOIN SCHOOL_CLASSROOM_MEMBERS m ON m.CLASSROOM_ID=cc.CLASSROOM_ID WHERE cc.CLASSROOM_ID=? AND cc.COURSE_ID=? AND m.USER_SUBJECT=? AND m.MEMBER_ROLE='TEACHER'", Integer.class, classId, courseId, teacher);
        if (allowed == null || allowed == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        if (!permissionConfirmed || title.isBlank() || title.length() > 100 || scenario.isBlank() || scenario.length() > 3000) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        if (file.isEmpty() || file.getSize() > 10L * 1024 * 1024) throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE);
        byte[] bytes = file.getBytes();
        if (bytes.length < 4 || bytes[0] != 0x1a || bytes[1] != 0x45 || (bytes[2] & 255) != 0xdf || (bytes[3] & 255) != 0xa3) throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE);
        jdbc.update(connection -> {
            var statement = connection.prepareStatement("INSERT INTO SCHOOL_TEACHER_STUDIO_VIDEOS (ID,CLASSROOM_ID,COURSE_ID,TEACHER_SUBJECT,TITLE,SCENARIO,FILE_CONTENT,CREATED_AT,PERMISSION_ATTESTED_AT) VALUES (?,?,?,?,?,?,?,SYSTIMESTAMP,SYSTIMESTAMP)");
            statement.setString(1, UUID.randomUUID().toString()); statement.setString(2, classId); statement.setString(3, courseId); statement.setString(4, teacher);
            statement.setString(5, title.trim()); statement.setString(6, scenario.trim()); statement.setBinaryStream(7, new ByteArrayInputStream(bytes), bytes.length); return statement;
        });
    }

    @GetMapping("/teacher/classes/{classId}/studio-videos")
    @PreAuthorize("hasRole('TEACHER')")
    public List<Video> teacherList(@PathVariable String classId, JwtAuthenticationToken authentication) {
        validateId(classId);
        return jdbc.query("SELECT v.ID,v.TITLE,v.SCENARIO FROM SCHOOL_TEACHER_STUDIO_VIDEOS v WHERE v.CLASSROOM_ID=? AND v.TEACHER_SUBJECT=? AND EXISTS (SELECT 1 FROM SCHOOL_CLASSROOM_MEMBERS m WHERE m.CLASSROOM_ID=v.CLASSROOM_ID AND m.USER_SUBJECT=? AND m.MEMBER_ROLE='TEACHER') ORDER BY v.CREATED_AT DESC FETCH FIRST 100 ROWS ONLY", (row, index) -> new Video(row.getString(1), row.getString(2), row.getString(3)), classId, subject(authentication), subject(authentication));
    }

    @DeleteMapping("/teacher/classes/{classId}/studio-videos/{id}")
    @PreAuthorize("hasRole('TEACHER')")
    @Transactional
    public void delete(@PathVariable String classId, @PathVariable String id, JwtAuthenticationToken authentication) {
        validateId(classId); validateId(id); String teacher = subject(authentication);
        if (jdbc.update("DELETE FROM SCHOOL_TEACHER_STUDIO_VIDEOS v WHERE v.ID=? AND v.CLASSROOM_ID=? AND v.TEACHER_SUBJECT=? AND EXISTS (SELECT 1 FROM SCHOOL_CLASSROOM_MEMBERS m WHERE m.CLASSROOM_ID=v.CLASSROOM_ID AND m.USER_SUBJECT=? AND m.MEMBER_ROLE='TEACHER')", id, classId, teacher, teacher) == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }

    @GetMapping("/me/courses/{courseId}/teacher-studio-videos")
    @PreAuthorize("hasRole('LEARNER')")
    public List<Video> list(@PathVariable String courseId, JwtAuthenticationToken authentication) {
        String learner = requireAccess(courseId, authentication);
        return jdbc.query("SELECT DISTINCT v.ID,v.TITLE,v.SCENARIO FROM SCHOOL_TEACHER_STUDIO_VIDEOS v JOIN SCHOOL_CLASSROOM_COURSES cc ON cc.CLASSROOM_ID=v.CLASSROOM_ID AND cc.COURSE_ID=v.COURSE_ID JOIN SCHOOL_CLASSROOM_MEMBERS m ON m.CLASSROOM_ID=v.CLASSROOM_ID AND m.USER_SUBJECT=? AND m.MEMBER_ROLE='LEARNER' WHERE v.COURSE_ID=? FETCH FIRST 100 ROWS ONLY", (row, index) -> new Video(row.getString(1), row.getString(2), row.getString(3)), learner, courseId);
    }

    @GetMapping("/me/courses/{courseId}/teacher-studio-videos/{id}")
    @PreAuthorize("hasRole('LEARNER')")
    public ResponseEntity<byte[]> video(@PathVariable String courseId, @PathVariable String id, JwtAuthenticationToken authentication) {
        validateId(id); String learner = requireAccess(courseId, authentication);
        List<byte[]> rows = jdbc.query("SELECT v.FILE_CONTENT FROM SCHOOL_TEACHER_STUDIO_VIDEOS v JOIN SCHOOL_CLASSROOM_COURSES cc ON cc.CLASSROOM_ID=v.CLASSROOM_ID AND cc.COURSE_ID=v.COURSE_ID JOIN SCHOOL_CLASSROOM_MEMBERS m ON m.CLASSROOM_ID=v.CLASSROOM_ID AND m.USER_SUBJECT=? AND m.MEMBER_ROLE='LEARNER' WHERE v.COURSE_ID=? AND v.ID=?", (row, index) -> row.getBytes(1), learner, courseId, id);
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType("video/webm")).cacheControl(CacheControl.noStore()).header("X-Content-Type-Options", "nosniff").body(rows.getFirst());
    }
    private String requireAccess(String courseId, JwtAuthenticationToken authentication) { validateId(courseId); String user = subject(authentication); if (!enrollments.canAccess(user, courseId)) throw new ResponseStatusException(HttpStatus.NOT_FOUND); return user; }
    private void validateId(String id) { try { UUID.fromString(id); } catch (RuntimeException exception) { throw new ResponseStatusException(HttpStatus.NOT_FOUND); } }
    private String subject(JwtAuthenticationToken authentication) { String user = authentication == null ? null : authentication.getToken().getSubject(); if (user == null || user.isBlank()) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED); return user; }
    public record Video(String id, String title, String scenario) {}
}
