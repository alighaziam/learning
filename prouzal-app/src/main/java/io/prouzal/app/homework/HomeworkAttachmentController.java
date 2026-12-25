package io.prouzal.app.homework;

import io.prouzal.learning.application.EnrollmentAccessService;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

import static org.springframework.http.HttpStatus.*;

@RestController
@RequestMapping("/api/v1")
public class HomeworkAttachmentController {
    private static final long MAX_FILE_SIZE = 10L * 1024 * 1024;
    private final JdbcTemplate jdbc;
    private final EnrollmentAccessService enrollments;

    public HomeworkAttachmentController(JdbcTemplate jdbc, EnrollmentAccessService enrollments) {
        this.jdbc = jdbc;
        this.enrollments = enrollments;
    }

    @PostMapping(value="/me/courses/{courseId}/homework/{homeworkId}/attachment", consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(CREATED)
    public AttachmentMetadata upload(@PathVariable String courseId, @PathVariable String homeworkId,
                                     @RequestPart("file") MultipartFile file, JwtAuthenticationToken authentication) throws IOException {
        String learner = requireLearnerAccess(courseId, authentication);
        validateId(homeworkId);
        Integer exists = jdbc.queryForObject("SELECT COUNT(*) FROM SCHOOL_HOMEWORK WHERE ID=? AND COURSE_ID=?", Integer.class, homeworkId, courseId);
        if (exists == null || exists == 0) throw new ResponseStatusException(NOT_FOUND);
        ValidatedFile validated = validateFile(file);
        String id = UUID.randomUUID().toString();
        String sql = "MERGE INTO SCHOOL_HOMEWORK_ATTACHMENTS target USING (SELECT ? HOMEWORK_ID, ? LEARNER_SUBJECT FROM DUAL) source " +
                "ON (target.HOMEWORK_ID=source.HOMEWORK_ID AND target.LEARNER_SUBJECT=source.LEARNER_SUBJECT) " +
                "WHEN MATCHED THEN UPDATE SET target.FILE_NAME=?,target.CONTENT_TYPE=?,target.FILE_SIZE=?,target.FILE_CONTENT=?,target.UPLOADED_AT=SYSTIMESTAMP " +
                "WHEN NOT MATCHED THEN INSERT (ID,HOMEWORK_ID,LEARNER_SUBJECT,FILE_NAME,CONTENT_TYPE,FILE_SIZE,FILE_CONTENT,UPLOADED_AT) " +
                "VALUES (?,source.HOMEWORK_ID,source.LEARNER_SUBJECT,?,?,?,?,SYSTIMESTAMP)";
        jdbc.update(connection -> {
            var statement = connection.prepareStatement(sql);
            statement.setString(1, homeworkId);
            statement.setString(2, learner);
            statement.setString(3, validated.fileName());
            statement.setString(4, validated.contentType());
            statement.setLong(5, validated.bytes().length);
            statement.setBinaryStream(6, new ByteArrayInputStream(validated.bytes()), validated.bytes().length);
            statement.setString(7, id);
            statement.setString(8, validated.fileName());
            statement.setString(9, validated.contentType());
            statement.setLong(10, validated.bytes().length);
            statement.setBinaryStream(11, new ByteArrayInputStream(validated.bytes()), validated.bytes().length);
            return statement;
        });
        return metadata(homeworkId, learner);
    }

    @GetMapping("/me/courses/{courseId}/homework/attachments")
    public java.util.List<AttachmentMetadata> learnerAttachments(@PathVariable String courseId, JwtAuthenticationToken authentication) {
        String learner = requireLearnerAccess(courseId, authentication);
        return jdbc.query("SELECT ID,HOMEWORK_ID,LEARNER_SUBJECT,FILE_NAME,CONTENT_TYPE,FILE_SIZE,UPLOADED_AT " +
                        "FROM SCHOOL_HOMEWORK_ATTACHMENTS a JOIN SCHOOL_HOMEWORK h ON h.ID=a.HOMEWORK_ID " +
                        "WHERE h.COURSE_ID=? AND a.LEARNER_SUBJECT=? ORDER BY a.UPLOADED_AT DESC",
                (row, n) -> new AttachmentMetadata(row.getString(1), row.getString(2), row.getString(3), row.getString(4),
                        row.getString(5), row.getLong(6), row.getTimestamp(7).toInstant()), courseId, learner);
    }

    @GetMapping("/me/courses/{courseId}/homework/{homeworkId}/attachment/metadata")
    public AttachmentMetadata metadataForLearner(@PathVariable String courseId, @PathVariable String homeworkId,
                                                   JwtAuthenticationToken authentication) {
        String learner = requireLearnerAccess(courseId, authentication);
        validateId(homeworkId);
        Integer exists = jdbc.queryForObject("SELECT COUNT(*) FROM SCHOOL_HOMEWORK WHERE ID=? AND COURSE_ID=?", Integer.class, homeworkId, courseId);
        if (exists == null || exists == 0) throw new ResponseStatusException(NOT_FOUND);
        return metadata(homeworkId, learner);
    }

    @GetMapping("/me/courses/{courseId}/homework/{homeworkId}/attachment")
    public ResponseEntity<byte[]> downloadForLearner(@PathVariable String courseId, @PathVariable String homeworkId,
                                                      JwtAuthenticationToken authentication) {
        String learner = requireLearnerAccess(courseId, authentication);
        validateId(homeworkId);
        Integer exists = jdbc.queryForObject("SELECT COUNT(*) FROM SCHOOL_HOMEWORK WHERE ID=? AND COURSE_ID=?", Integer.class, homeworkId, courseId);
        if (exists == null || exists == 0) throw new ResponseStatusException(NOT_FOUND);
        return download(homeworkId, learner);
    }

    @GetMapping("/teacher/homework/{homeworkId}/submissions/{submissionId}/attachment")
    @PreAuthorize("hasRole('TEACHER')")
    public ResponseEntity<byte[]> downloadForTeacher(@PathVariable String homeworkId, @PathVariable String submissionId,
                                                      @RequestParam String classId, JwtAuthenticationToken authentication) {
        validateId(homeworkId);
        validateId(submissionId);
        validateId(classId);
        String teacher = subject(authentication);
        Integer allowed = jdbc.queryForObject("SELECT COUNT(*) FROM SCHOOL_HOMEWORK_SUBMISSIONS s JOIN SCHOOL_HOMEWORK h ON h.ID=s.HOMEWORK_ID " +
                        "JOIN SCHOOL_CLASSROOM_COURSES cc ON cc.COURSE_ID=h.COURSE_ID " +
                        "JOIN SCHOOL_CLASSROOM_MEMBERS tm ON tm.CLASSROOM_ID=cc.CLASSROOM_ID " +
                        "JOIN SCHOOL_CLASSROOM_MEMBERS lm ON lm.CLASSROOM_ID=cc.CLASSROOM_ID AND lm.USER_SUBJECT=s.LEARNER_SUBJECT AND lm.MEMBER_ROLE='LEARNER' " +
                        "WHERE s.ID=? AND s.HOMEWORK_ID=? AND cc.CLASSROOM_ID=? AND tm.USER_SUBJECT=? AND tm.MEMBER_ROLE='TEACHER'",
                Integer.class, submissionId, homeworkId, classId, teacher);
        if (allowed == null || allowed == 0) throw new ResponseStatusException(NOT_FOUND);
        String learner = jdbc.queryForObject("SELECT LEARNER_SUBJECT FROM SCHOOL_HOMEWORK_SUBMISSIONS WHERE ID=? AND HOMEWORK_ID=?",
                String.class, submissionId, homeworkId);
        return download(homeworkId, learner);
    }

    @GetMapping("/teacher/homework/{homeworkId}/attachments")
    @PreAuthorize("hasRole('TEACHER')")
    public java.util.List<AttachmentMetadata> metadataForTeacherHomework(@PathVariable String homeworkId,
                                                                         @RequestParam String classId,
                                                                         JwtAuthenticationToken authentication) {
        validateId(homeworkId);
        validateId(classId);
        String teacher = subject(authentication);
        return jdbc.query("SELECT a.ID,a.HOMEWORK_ID,a.LEARNER_SUBJECT,a.FILE_NAME,a.CONTENT_TYPE,a.FILE_SIZE,a.UPLOADED_AT " +
                        "FROM SCHOOL_HOMEWORK_ATTACHMENTS a JOIN SCHOOL_HOMEWORK_SUBMISSIONS s ON s.HOMEWORK_ID=a.HOMEWORK_ID AND s.LEARNER_SUBJECT=a.LEARNER_SUBJECT " +
                        "JOIN SCHOOL_HOMEWORK h ON h.ID=s.HOMEWORK_ID JOIN SCHOOL_CLASSROOM_COURSES cc ON cc.COURSE_ID=h.COURSE_ID " +
                        "JOIN SCHOOL_CLASSROOM_MEMBERS tm ON tm.CLASSROOM_ID=cc.CLASSROOM_ID " +
                        "JOIN SCHOOL_CLASSROOM_MEMBERS lm ON lm.CLASSROOM_ID=cc.CLASSROOM_ID AND lm.USER_SUBJECT=s.LEARNER_SUBJECT AND lm.MEMBER_ROLE='LEARNER' " +
                        "WHERE a.HOMEWORK_ID=? AND cc.CLASSROOM_ID=? AND tm.USER_SUBJECT=? AND tm.MEMBER_ROLE='TEACHER' ORDER BY a.UPLOADED_AT DESC",
                (row, n) -> new AttachmentMetadata(row.getString(1), row.getString(2), row.getString(3), row.getString(4),
                        row.getString(5), row.getLong(6), row.getTimestamp(7).toInstant()), homeworkId, classId, teacher);
    }

    @GetMapping("/teacher/homework/{homeworkId}/submissions/{submissionId}/attachment/metadata")
    @PreAuthorize("hasRole('TEACHER')")
    public AttachmentMetadata metadataForTeacher(@PathVariable String homeworkId, @PathVariable String submissionId,
                                                  @RequestParam String classId, JwtAuthenticationToken authentication) {
        validateId(homeworkId);
        validateId(submissionId);
        validateId(classId);
        String teacher = subject(authentication);
        return jdbc.query("SELECT a.ID,a.HOMEWORK_ID,a.LEARNER_SUBJECT,a.FILE_NAME,a.CONTENT_TYPE,a.FILE_SIZE,a.UPLOADED_AT " +
                        "FROM SCHOOL_HOMEWORK_ATTACHMENTS a JOIN SCHOOL_HOMEWORK_SUBMISSIONS s ON s.HOMEWORK_ID=a.HOMEWORK_ID AND s.LEARNER_SUBJECT=a.LEARNER_SUBJECT " +
                        "JOIN SCHOOL_HOMEWORK h ON h.ID=s.HOMEWORK_ID JOIN SCHOOL_CLASSROOM_COURSES cc ON cc.COURSE_ID=h.COURSE_ID " +
                        "JOIN SCHOOL_CLASSROOM_MEMBERS tm ON tm.CLASSROOM_ID=cc.CLASSROOM_ID " +
                        "JOIN SCHOOL_CLASSROOM_MEMBERS lm ON lm.CLASSROOM_ID=cc.CLASSROOM_ID AND lm.USER_SUBJECT=s.LEARNER_SUBJECT AND lm.MEMBER_ROLE='LEARNER' " +
                        "WHERE a.HOMEWORK_ID=? AND s.ID=? AND cc.CLASSROOM_ID=? AND tm.USER_SUBJECT=? AND tm.MEMBER_ROLE='TEACHER'",
                (row, n) -> new AttachmentMetadata(row.getString(1), row.getString(2), row.getString(3), row.getString(4),
                        row.getString(5), row.getLong(6), row.getTimestamp(7).toInstant()), homeworkId, submissionId, classId, teacher)
                .stream().findFirst().orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
    }

    private ResponseEntity<byte[]> download(String homeworkId, String learner) {
        AttachmentData data = jdbc.query("SELECT FILE_NAME,CONTENT_TYPE,FILE_CONTENT FROM SCHOOL_HOMEWORK_ATTACHMENTS WHERE HOMEWORK_ID=? AND LEARNER_SUBJECT=?",
                (row, n) -> new AttachmentData(row.getString(1), row.getString(2), row.getBytes(3)), homeworkId, learner)
                .stream().findFirst().orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(data.contentType()))
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(data.fileName(), StandardCharsets.UTF_8).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(data.bytes());
    }

    private AttachmentMetadata metadata(String homeworkId, String learner) {
        return jdbc.query("SELECT ID,HOMEWORK_ID,LEARNER_SUBJECT,FILE_NAME,CONTENT_TYPE,FILE_SIZE,UPLOADED_AT " +
                        "FROM SCHOOL_HOMEWORK_ATTACHMENTS WHERE HOMEWORK_ID=? AND LEARNER_SUBJECT=?",
                (row, n) -> new AttachmentMetadata(row.getString(1), row.getString(2), row.getString(3), row.getString(4),
                        row.getString(5), row.getLong(6), row.getTimestamp(7).toInstant()), homeworkId, learner)
                .stream().findFirst().orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
    }

    private ValidatedFile validateFile(MultipartFile file) throws IOException {
        if (file == null || file.isEmpty() || file.getSize() > MAX_FILE_SIZE)
            throw new ResponseStatusException(PAYLOAD_TOO_LARGE, "File must be between 1 byte and 10 MB");
        String original = StringUtils.cleanPath(file.getOriginalFilename() == null ? "" : file.getOriginalFilename());
        String name = original.substring(original.lastIndexOf('/') + 1).replaceAll("[\\r\\n\\p{Cntrl}]", "").trim();
        if (name.isBlank() || name.length() > 180 || name.contains(".."))
            throw new ResponseStatusException(BAD_REQUEST, "Invalid file name");
        byte[] bytes = file.getBytes();
        String extension = name.contains(".") ? name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT) : "";
        String contentType;
        if ("pdf".equals(extension) && startsWith(bytes, "%PDF-".getBytes(StandardCharsets.US_ASCII))) contentType = "application/pdf";
        else if (("jpg".equals(extension) || "jpeg".equals(extension)) && bytes.length >= 3 && (bytes[0]&255)==0xFF && (bytes[1]&255)==0xD8 && (bytes[2]&255)==0xFF) contentType = "image/jpeg";
        else if ("png".equals(extension) && startsWith(bytes, new byte[]{(byte)0x89,0x50,0x4E,0x47,0x0D,0x0A,0x1A,0x0A})) contentType = "image/png";
        else if ("txt".equals(extension) && isPlainText(bytes)) contentType = "text/plain";
        else throw new ResponseStatusException(UNSUPPORTED_MEDIA_TYPE, "Only PDF, PNG, JPG and TXT files are supported");
        return new ValidatedFile(name, contentType, bytes);
    }

    private boolean startsWith(byte[] bytes, byte[] prefix) {
        if (bytes.length < prefix.length) return false;
        for (int i=0;i<prefix.length;i++) if (bytes[i] != prefix[i]) return false;
        return true;
    }

    private boolean isPlainText(byte[] bytes) {
        for (byte value : bytes) if (value == 0) return false;
        return true;
    }

    private String requireLearnerAccess(String courseId, JwtAuthenticationToken authentication) {
        validateId(courseId);
        String learner = subject(authentication);
        if (!enrollments.canAccess(learner, courseId)) throw new ResponseStatusException(NOT_FOUND);
        return learner;
    }

    private String subject(JwtAuthenticationToken authentication) {
        String value = authentication == null ? null : authentication.getToken().getSubject();
        if (value == null || value.isBlank()) throw new ResponseStatusException(UNAUTHORIZED);
        return value;
    }

    private void validateId(String value) {
        try { UUID.fromString(value); } catch (RuntimeException ex) { throw new ResponseStatusException(NOT_FOUND); }
    }

    private record ValidatedFile(String fileName, String contentType, byte[] bytes) {}
    private record AttachmentData(String fileName, String contentType, byte[] bytes) {}
    public record AttachmentMetadata(String id, String homeworkId, String learnerSubject, String fileName,
                                     String contentType, long fileSize, Instant uploadedAt) {}
}
