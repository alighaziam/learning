package io.prouzal.app.academic;

import io.prouzal.assessment.api.dto.TeacherAssessmentGradeSummary;
import io.prouzal.assessment.application.AssessmentService;
import io.prouzal.kernel.audit.AuditService;
import org.springframework.http.HttpStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/teacher/classes/{classId}/gradebook")
@PreAuthorize("hasRole('TEACHER')")
public class ClassGradebookController {
    private final JdbcTemplate jdbc;
    private final AssessmentService assessments;
    private static final Logger log = LoggerFactory.getLogger(ClassGradebookController.class);
    private final AuditService audit;
    private final TeacherGradebookAuditRecorder readAudit;

    public ClassGradebookController(JdbcTemplate jdbc, AssessmentService assessments, AuditService audit) {
        this(jdbc, assessments, audit, null);
    }

    @Autowired
    public ClassGradebookController(JdbcTemplate jdbc, AssessmentService assessments, AuditService audit,
                                    TeacherGradebookAuditRecorder readAudit) {
        this.jdbc = jdbc;
        this.assessments = assessments;
        this.audit = audit;
        this.readAudit = readAudit;
    }

    @PutMapping("/assessment-attempts/{attemptId}/grade")
    @Transactional
    public io.prouzal.assessment.api.dto.AttemptResponse gradeAssessmentAttempt(@PathVariable String classId, @PathVariable String attemptId, @jakarta.validation.Valid @RequestBody io.prouzal.assessment.api.dto.GradeAttemptRequest request, JwtAuthenticationToken authentication) {
        validateId(classId);
        String teacher = authentication == null ? null : authentication.getToken().getSubject();
        if (teacher == null || teacher.isBlank()) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        Integer authorized = jdbc.queryForObject("SELECT COUNT(*) FROM ASSESSMENT_ATTEMPTS a JOIN ASSESSMENTS ass ON ass.ID=a.ASSESSMENT_ID JOIN SCHOOL_CLASSROOM_COURSES cc ON cc.COURSE_ID=ass.COURSE_ID AND cc.CLASSROOM_ID=? JOIN SCHOOL_CLASSROOM_MEMBERS tm ON tm.CLASSROOM_ID=cc.CLASSROOM_ID AND tm.USER_SUBJECT=? AND tm.MEMBER_ROLE='TEACHER' JOIN SCHOOL_CLASSROOM_MEMBERS lm ON lm.CLASSROOM_ID=cc.CLASSROOM_ID AND lm.USER_SUBJECT=a.LEARNER_SUBJECT AND lm.MEMBER_ROLE='LEARNER' WHERE a.ID=? AND a.STATUS='AWAITING_REVIEW'", Integer.class, classId, teacher, attemptId);
        if (authorized == null || authorized == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        var graded = assessments.gradeAttempt(attemptId, request);
        audit.record(teacher, "TEACHER_ASSESSMENT_ATTEMPT_GRADED", "ASSESSMENT_ATTEMPT", attemptId,
                "SUCCESS", null, "classroomId=" + classId);
        return graded;
    }

    @GetMapping("/pending-assessments")
    public List<PendingAssessmentReview> pendingAssessmentReviews(@PathVariable String classId, JwtAuthenticationToken authentication) {
        validateId(classId);
        String teacher = authentication == null ? null : authentication.getToken().getSubject();
        if (teacher == null || teacher.isBlank()) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        List<PendingAssessmentReview> pending = jdbc.query("SELECT a.ID ATTEMPT_ID,a.ASSESSMENT_ID,ass.TITLE ASSESSMENT_TITLE,a.LEARNER_SUBJECT,NVL(u.DISPLAY_NAME,a.LEARNER_SUBJECT) LEARNER_NAME,a.STARTED_AT FROM ASSESSMENT_ATTEMPTS a JOIN ASSESSMENTS ass ON ass.ID=a.ASSESSMENT_ID JOIN SCHOOL_CLASSROOM_COURSES cc ON cc.COURSE_ID=ass.COURSE_ID AND cc.CLASSROOM_ID=? JOIN SCHOOL_CLASSROOM_MEMBERS tm ON tm.CLASSROOM_ID=cc.CLASSROOM_ID AND tm.USER_SUBJECT=? AND tm.MEMBER_ROLE='TEACHER' JOIN SCHOOL_CLASSROOM_MEMBERS lm ON lm.CLASSROOM_ID=cc.CLASSROOM_ID AND lm.USER_SUBJECT=a.LEARNER_SUBJECT AND lm.MEMBER_ROLE='LEARNER' LEFT JOIN APP_USERS u ON u.EXTERNAL_SUBJECT=a.LEARNER_SUBJECT WHERE a.STATUS='AWAITING_REVIEW' ORDER BY a.STARTED_AT ASC,a.ID ASC",
                (rs,row)->new PendingAssessmentReview(rs.getString("ATTEMPT_ID"),rs.getString("ASSESSMENT_ID"),rs.getString("ASSESSMENT_TITLE"),rs.getString("LEARNER_SUBJECT"),rs.getString("LEARNER_NAME"),rs.getTimestamp("STARTED_AT").toInstant()),classId,teacher);
        recordRead(teacher, "TEACHER_PENDING_ASSESSMENT_REVIEWS_VIEW", "CLASSROOM", classId,
                "items=" + pending.size());
        return pending;
    }

    @GetMapping("/assessment-attempts/{attemptId}")
    public io.prouzal.assessment.api.dto.AttemptReviewResponse assessmentAttemptReview(@PathVariable String classId,@PathVariable String attemptId,JwtAuthenticationToken authentication) {
        validateId(classId);
        String teacher=authentication==null?null:authentication.getToken().getSubject();
        if(teacher==null||teacher.isBlank())throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        Integer authorized=jdbc.queryForObject("SELECT COUNT(*) FROM ASSESSMENT_ATTEMPTS a JOIN ASSESSMENTS ass ON ass.ID=a.ASSESSMENT_ID JOIN SCHOOL_CLASSROOM_COURSES cc ON cc.COURSE_ID=ass.COURSE_ID AND cc.CLASSROOM_ID=? JOIN SCHOOL_CLASSROOM_MEMBERS tm ON tm.CLASSROOM_ID=cc.CLASSROOM_ID AND tm.USER_SUBJECT=? AND tm.MEMBER_ROLE='TEACHER' JOIN SCHOOL_CLASSROOM_MEMBERS lm ON lm.CLASSROOM_ID=cc.CLASSROOM_ID AND lm.USER_SUBJECT=a.LEARNER_SUBJECT AND lm.MEMBER_ROLE='LEARNER' WHERE a.ID=? AND a.STATUS IN ('AWAITING_REVIEW','SUBMITTED')",Integer.class,classId,teacher,attemptId);
        if(authorized==null||authorized==0)throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        var review = assessments.teacherReviewAttempt(attemptId);
        recordRead(teacher, "TEACHER_ASSESSMENT_ATTEMPT_REVIEW_VIEW", "ASSESSMENT_ATTEMPT",
                attemptId, "classroomId=" + classId);
        return review;
    }

    @GetMapping
    public GradebookPage getGradebook(@PathVariable String classId,
                                      @RequestParam(required = false) String q,
                                      @RequestParam(defaultValue = "0") int page,
                                      @RequestParam(defaultValue = "20") int size,
                                      JwtAuthenticationToken authentication) {
        validateId(classId);
        if (page < 0 || size < 1 || size > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid page or size");
        }
        String teacher = authentication == null ? null : authentication.getToken().getSubject();
        if (teacher == null || teacher.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
        Integer authorized = jdbc.queryForObject(
                "SELECT COUNT(*) FROM SCHOOL_CLASSROOM_MEMBERS WHERE CLASSROOM_ID=? AND USER_SUBJECT=? AND MEMBER_ROLE='TEACHER'",
                Integer.class, classId, teacher);
        if (authorized == null || authorized == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }

        String term = q == null ? "" : q.trim();
        if (term.length() > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Search term must not exceed 100 characters");
        }
        String searchClause = term.isEmpty() ? ""
                : " AND (LOWER(NVL(u.DISPLAY_NAME,lm.USER_SUBJECT)) LIKE LOWER(?)"
                + " OR LOWER(NVL(u.EMAIL,' ')) LIKE LOWER(?) OR LOWER(lm.USER_SUBJECT) LIKE LOWER(?))";
        String rosterCountSql = "SELECT COUNT(*) FROM SCHOOL_CLASSROOM_MEMBERS lm"
                + " LEFT JOIN APP_USERS u ON u.EXTERNAL_SUBJECT=lm.USER_SUBJECT"
                + " WHERE lm.CLASSROOM_ID=? AND lm.MEMBER_ROLE='LEARNER'" + searchClause;
        List<Object> rosterArgs = new ArrayList<>();
        rosterArgs.add(classId);
        if (!term.isEmpty()) {
            rosterArgs.add("%" + term + "%");
            rosterArgs.add("%" + term + "%");
            rosterArgs.add("%" + term + "%");
        }
        Long total = jdbc.queryForObject(rosterCountSql, Long.class, rosterArgs.toArray());

        String sql = "WITH homework_stats AS ("
                + " SELECT s.LEARNER_SUBJECT,COUNT(DISTINCT s.ID) SUBMISSION_COUNT,"
                + " COUNT(DISTINCT CASE WHEN s.SCORE IS NOT NULL AND s.MAX_SCORE IS NOT NULL THEN s.ID END) GRADED_COUNT,"
                + " NVL(SUM(CASE WHEN s.SCORE IS NOT NULL AND s.MAX_SCORE IS NOT NULL THEN s.SCORE ELSE 0 END),0) EARNED_SCORE,"
                + " NVL(SUM(CASE WHEN s.SCORE IS NOT NULL AND s.MAX_SCORE IS NOT NULL THEN s.MAX_SCORE ELSE 0 END),0) MAX_SCORE,"
                + " CASE WHEN SUM(CASE WHEN s.SCORE IS NOT NULL AND s.MAX_SCORE IS NOT NULL THEN s.MAX_SCORE ELSE 0 END)>0"
                + " THEN ROUND(SUM(CASE WHEN s.SCORE IS NOT NULL AND s.MAX_SCORE IS NOT NULL THEN s.SCORE ELSE 0 END)*100/"
                + " SUM(CASE WHEN s.SCORE IS NOT NULL AND s.MAX_SCORE IS NOT NULL THEN s.MAX_SCORE ELSE 0 END),2) END PERCENTAGE"
                + " FROM SCHOOL_CLASSROOM_COURSES cc JOIN SCHOOL_HOMEWORK h ON h.COURSE_ID=cc.COURSE_ID"
                + " JOIN SCHOOL_HOMEWORK_SUBMISSIONS s ON s.HOMEWORK_ID=h.ID"
                + " WHERE cc.CLASSROOM_ID=? GROUP BY s.LEARNER_SUBJECT"
                + ") SELECT lm.USER_SUBJECT,NVL(u.DISPLAY_NAME,lm.USER_SUBJECT) DISPLAY_NAME,u.EMAIL EMAIL,"
                + " NVL(hs.SUBMISSION_COUNT,0) SUBMISSION_COUNT,NVL(hs.GRADED_COUNT,0) GRADED_COUNT,"
                + " NVL(hs.EARNED_SCORE,0) EARNED_SCORE,NVL(hs.MAX_SCORE,0) MAX_SCORE,hs.PERCENTAGE"
                + " FROM SCHOOL_CLASSROOM_MEMBERS lm LEFT JOIN APP_USERS u ON u.EXTERNAL_SUBJECT=lm.USER_SUBJECT"
                + " LEFT JOIN homework_stats hs ON hs.LEARNER_SUBJECT=lm.USER_SUBJECT"
                + " WHERE lm.CLASSROOM_ID=? AND lm.MEMBER_ROLE='LEARNER'" + searchClause
                + " ORDER BY NVL(u.DISPLAY_NAME,lm.USER_SUBJECT),lm.USER_SUBJECT OFFSET ? ROWS FETCH NEXT ? ROWS ONLY";

        List<Object> parameters = new ArrayList<>();
        parameters.add(classId);
        parameters.add(classId);
        if (!term.isEmpty()) {
            parameters.add("%" + term + "%");
            parameters.add("%" + term + "%");
            parameters.add("%" + term + "%");
        }
        parameters.add((long) page * size);
        parameters.add(size);
        List<GradebookRow> roster = jdbc.query(sql, (rs, row) -> new GradebookRow(
                rs.getString("USER_SUBJECT"), rs.getString("DISPLAY_NAME"), rs.getString("EMAIL"),
                rs.getLong("SUBMISSION_COUNT"), rs.getLong("GRADED_COUNT"),
                rs.getBigDecimal("EARNED_SCORE"), rs.getBigDecimal("MAX_SCORE"),
                rs.getBigDecimal("PERCENTAGE"), 0, 0, 0, null), parameters.toArray());

        if (roster.isEmpty()) {
            var empty = new GradebookPage(roster, page, size, total == null ? 0 : total);
            recordRead(teacher, "TEACHER_GRADEBOOK_VIEW", "CLASSROOM", classId,
                    "page=" + page + ";size=" + size + ";items=0");
            return empty;
        }
        List<String> learnerSubjects = roster.stream().map(GradebookRow::learnerSubject).distinct().toList();
        List<String> courseIds = jdbc.queryForList(
                "SELECT COURSE_ID FROM SCHOOL_CLASSROOM_COURSES WHERE CLASSROOM_ID=?",
                String.class, classId).stream().distinct().toList();
        Map<String, TeacherAssessmentGradeSummary> assessmentByLearnerCourse =
                assessments.teacherGradeSummaries(learnerSubjects, courseIds).stream()
                        .collect(Collectors.toMap(
                                summary -> summary.learnerSubject() + "\u0000" + summary.courseId(),
                                Function.identity(), (left, right) -> left));
        // Course scores are aggregated across the courses assigned to this classroom.
        // AssessmentService owns attempt selection and assessment-to-course mapping.
        Map<String, TeacherAssessmentGradeSummary> assessmentByLearner = assessmentByLearnerCourse.values().stream()
                .collect(Collectors.toMap(TeacherAssessmentGradeSummary::learnerSubject, Function.identity(),
                        (left, right) -> new TeacherAssessmentGradeSummary(left.learnerSubject(), left.courseId(),
                                left.assessmentCount() + right.assessmentCount(),
                                left.earnedPoints() + right.earnedPoints(),
                                left.totalPoints() + right.totalPoints(),
                                percentage(left.earnedPoints() + right.earnedPoints(),
                                        left.totalPoints() + right.totalPoints()))));
        List<GradebookRow> rows = roster.stream().map(row -> {
            TeacherAssessmentGradeSummary summary = assessmentByLearner.get(row.learnerSubject());
            return new GradebookRow(row.learnerSubject(), row.learnerName(), row.email(),
                    row.submissionCount(), row.gradedCount(), row.earnedScore(), row.maxScore(), row.percentage(),
                    summary == null ? 0 : summary.assessmentCount(),
                    summary == null ? 0 : summary.earnedPoints(),
                    summary == null ? 0 : summary.totalPoints(),
                    summary == null ? null : summary.percentage());
        }).toList();
        GradebookPage result = new GradebookPage(rows, page, size, total == null ? 0 : total);
        recordRead(teacher, "TEACHER_GRADEBOOK_VIEW", "CLASSROOM", classId,
                "page=" + page + ";size=" + size + ";items=" + rows.size());
        return result;
    }

    private void recordRead(String actor, String action, String entityType, String entityId, String details) {
        if (readAudit == null) return;
        try {
            readAudit.recordRead(actor, action, entityType, entityId, details);
        } catch (RuntimeException exception) {
            // Preserve the completed read; a failed audit write must not turn a
            // successful gradebook response into an apparent application failure.
            log.error("Unable to persist teacher gradebook read audit event for action {}", action, exception);
        }
    }

    private BigDecimal percentage(long earned, long total) {
        return total == 0 ? null : BigDecimal.valueOf(earned).multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(total), 2, java.math.RoundingMode.HALF_UP);
    }

    private void validateId(String value) {
        try {
            UUID.fromString(value);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
    }

    public record PendingAssessmentReview(String attemptId,String assessmentId,String assessmentTitle,String learnerSubject,String learnerName,java.time.Instant startedAt) {}

    public record GradebookRow(String learnerSubject, String learnerName, String email,
                               long submissionCount, long gradedCount, BigDecimal earnedScore,
                               BigDecimal maxScore, BigDecimal percentage, long assessmentCount,
                               long assessmentEarnedPoints, long assessmentTotalPoints,
                               BigDecimal assessmentPercentage) {}
    public record GradebookPage(List<GradebookRow> items, int page, int size, long totalElements) {}
}