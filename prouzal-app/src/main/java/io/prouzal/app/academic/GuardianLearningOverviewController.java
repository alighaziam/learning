package io.prouzal.app.academic;

import io.prouzal.assessment.application.AssessmentService;
import io.prouzal.catalog.application.CourseCatalogService;
import io.prouzal.learning.application.port.PublishedLessonLookup;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("/api/v1/guardian/children")
@PreAuthorize("isAuthenticated()")
public class GuardianLearningOverviewController {
    private final JdbcTemplate jdbc;
    private final CourseCatalogService catalog;
    private final PublishedLessonLookup publishedLessons;
    private static final Logger log = LoggerFactory.getLogger(GuardianLearningOverviewController.class);
    private final AssessmentService assessments;
    private final GuardianOverviewAuditRecorder auditRecorder;

    public GuardianLearningOverviewController(JdbcTemplate jdbc, CourseCatalogService catalog,
            PublishedLessonLookup publishedLessons, AssessmentService assessments) {
        this(jdbc, catalog, publishedLessons, assessments, null);
    }

    @Autowired
    public GuardianLearningOverviewController(JdbcTemplate jdbc, CourseCatalogService catalog,
            PublishedLessonLookup publishedLessons, AssessmentService assessments,
            GuardianOverviewAuditRecorder auditRecorder) {
        this.jdbc = jdbc;
        this.catalog = catalog;
        this.publishedLessons = publishedLessons;
        this.assessments = assessments;
        this.auditRecorder = auditRecorder;
    }

    @GetMapping("/{learnerSubject}/overview")
    public GuardianOverview overview(@PathVariable String learnerSubject,
                                     JwtAuthenticationToken authentication) {
        String guardian = subject(authentication);
        if (learnerSubject == null || learnerSubject.isBlank() || learnerSubject.length() > 255)
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        String guardianLinkId = requireActiveLink(guardian, learnerSubject);

        Map<String, Object> enrollmentStats = jdbc.queryForMap("""
                SELECT COUNT(*) TOTAL_COURSES,
                       COUNT(CASE WHEN STATUS='COMPLETED' THEN 1 END) COMPLETED_COURSES,
                       COUNT(CASE WHEN STATUS='ACTIVE' THEN 1 END) ACTIVE_COURSES
                  FROM LEARNING_ENROLLMENTS
                 WHERE LEARNER_SUBJECT=? AND STATUS<>'CANCELLED'
                """, learnerSubject);
        Map<String, Object> attendanceStats = jdbc.queryForMap("""
                SELECT COUNT(*) TOTAL,
                       COUNT(CASE WHEN STATUS='PRESENT' THEN 1 END) PRESENT_COUNT,
                       COUNT(CASE WHEN STATUS='ABSENT' THEN 1 END) ABSENT_COUNT,
                       COUNT(CASE WHEN STATUS='LATE' THEN 1 END) LATE_COUNT,
                       COUNT(CASE WHEN STATUS='EXCUSED' THEN 1 END) EXCUSED_COUNT
                  FROM SCHOOL_ATTENDANCE_RECORDS
                 WHERE LEARNER_SUBJECT=?
                """, learnerSubject);
        Long certificateCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM LEARNING_CERTIFICATES WHERE LEARNER_SUBJECT=?",
                Long.class, learnerSubject);

        List<EnrollmentRow> enrollments = jdbc.query("""
                SELECT ID,COURSE_ID,STATUS,UPDATED_AT
                  FROM LEARNING_ENROLLMENTS
                 WHERE LEARNER_SUBJECT=? AND STATUS<>'CANCELLED'
                 ORDER BY UPDATED_AT DESC,COURSE_ID ASC,ID ASC
                 FETCH FIRST 100 ROWS ONLY
                """, (rs, row) -> new EnrollmentRow(rs.getString("ID"), rs.getString("COURSE_ID"),
                rs.getString("STATUS"), rs.getTimestamp("UPDATED_AT") == null ? null
                : rs.getTimestamp("UPDATED_AT").toInstant()), learnerSubject);

        Set<String> courseIds = new LinkedHashSet<>();
        enrollments.forEach(enrollment -> courseIds.add(enrollment.courseId()));
        Map<String, String> courseTitles = new LinkedHashMap<>();
        if (!courseIds.isEmpty())
            catalog.findSummariesByIds(courseIds, "").forEach(course -> courseTitles.put(course.id(), course.title()));

        Map<String, Set<String>> completedByEnrollment = new LinkedHashMap<>();
        enrollments.forEach(enrollment -> completedByEnrollment.put(enrollment.id(), new LinkedHashSet<>()));
        if (!enrollments.isEmpty()) {
            String placeholders = String.join(",", java.util.Collections.nCopies(enrollments.size(), "?"));
            jdbc.query("SELECT ENROLLMENT_ID,LESSON_ID FROM LEARNING_LESSON_PROGRESS "
                    + "WHERE COMPLETED=1 AND ENROLLMENT_ID IN (" + placeholders + ")", rs -> {
                completedByEnrollment.computeIfAbsent(rs.getString("ENROLLMENT_ID"), ignored -> new LinkedHashSet<>())
                        .add(rs.getString("LESSON_ID"));
            }, enrollments.stream().map(EnrollmentRow::id).toArray());
        }
        Map<String, Set<String>> publishedByCourse = courseIds.isEmpty()
                ? Map.of() : publishedLessons.publishedLessonIds(courseIds);
        List<CourseProgress> progress = new ArrayList<>();
        for (EnrollmentRow enrollment : enrollments) {
            Set<String> published = publishedByCourse.getOrDefault(enrollment.courseId(), Set.of());
            long completed = completedByEnrollment.getOrDefault(enrollment.id(), Set.of())
                    .stream().filter(published::contains).count();
            Integer percentage = published.isEmpty() ? null : (int) Math.round(completed * 100.0 / published.size());
            progress.add(new CourseProgress(enrollment.courseId(),
                    courseTitles.getOrDefault(enrollment.courseId(), enrollment.courseId()), enrollment.status(),
                    published.size(), completed, percentage, enrollment.updatedAt()));
        }

        List<AttendanceItem> recentAttendance = jdbc.query("""
                SELECT s.ATTENDANCE_DATE,s.COURSE_ID,cl.TITLE CLASSROOM_TITLE,r.STATUS
                  FROM SCHOOL_ATTENDANCE_RECORDS r
                  JOIN SCHOOL_ATTENDANCE_SESSIONS s ON s.ID=r.SESSION_ID
                  LEFT JOIN SCHOOL_CLASSROOMS cl ON cl.ID=s.CLASSROOM_ID
                 WHERE r.LEARNER_SUBJECT=?
                 ORDER BY s.ATTENDANCE_DATE DESC,s.ID DESC
                 FETCH FIRST 10 ROWS ONLY
                """, (rs, row) -> new AttendanceItem(rs.getDate("ATTENDANCE_DATE").toLocalDate(),
                rs.getString("COURSE_ID"), null, rs.getString("CLASSROOM_TITLE"), rs.getString("STATUS")),
                learnerSubject);
        Set<String> attendanceCourseIds = new LinkedHashSet<>();
        recentAttendance.forEach(item -> attendanceCourseIds.add(item.courseId()));
        if (!attendanceCourseIds.isEmpty())
            catalog.findSummariesByIds(attendanceCourseIds, "").forEach(course -> courseTitles.put(course.id(), course.title()));
        recentAttendance = recentAttendance.stream().map(item -> new AttendanceItem(item.date(), item.courseId(),
                courseTitles.getOrDefault(item.courseId(), item.courseId()), item.classroomTitle(), item.status())).toList();

        List<CertificateItem> certificates = jdbc.query("""
                SELECT COURSE_TITLE,SERIAL_NO,ISSUED_AT
                  FROM LEARNING_CERTIFICATES
                 WHERE LEARNER_SUBJECT=?
                 ORDER BY ISSUED_AT DESC
                 FETCH FIRST 20 ROWS ONLY
                """, (rs, row) -> new CertificateItem(rs.getString("COURSE_TITLE"), rs.getString("SERIAL_NO"),
                rs.getTimestamp("ISSUED_AT").toInstant()), learnerSubject);

        List<GradeSummary> grades = assessments.learnerGradeSummaries(learnerSubject).stream()
                .map(item -> new GradeSummary(item.courseId(),
                        courseTitles.getOrDefault(item.courseId(), item.courseId()),
                        item.assessmentCount(), item.earnedPoints(), item.totalPoints(), item.percentage()))
                .toList();

        GuardianOverview result = new GuardianOverview(number(enrollmentStats, "TOTAL_COURSES"),
                number(enrollmentStats, "COMPLETED_COURSES"), number(enrollmentStats, "ACTIVE_COURSES"),
                number(attendanceStats, "TOTAL"), number(attendanceStats, "PRESENT_COUNT"),
                number(attendanceStats, "ABSENT_COUNT"), number(attendanceStats, "LATE_COUNT"),
                number(attendanceStats, "EXCUSED_COUNT"), certificateCount == null ? 0 : certificateCount,
                progress, recentAttendance, certificates, grades);
        recordOverviewRead(guardian, guardianLinkId);
        return result;
    }

    private String requireActiveLink(String guardian, String learner) {
        List<String> links = jdbc.queryForList("""
                SELECT ID FROM SCHOOL_GUARDIAN_LINKS
                 WHERE GUARDIAN_SUBJECT=? AND LEARNER_SUBJECT=? AND STATUS='ACTIVE'
                 ORDER BY CREATED_AT DESC FETCH FIRST 1 ROWS ONLY
                """, String.class, guardian, learner);
        if (links.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return links.getFirst();
    }

    private void recordOverviewRead(String guardian, String guardianLinkId) {
        if (auditRecorder == null) return;
        try {
            auditRecorder.recordRead(guardian, guardianLinkId);
        } catch (RuntimeException exception) {
            // Audit storage failure must not turn an authorized read into an API failure.
            log.error("Unable to persist guardian overview access audit event", exception);
        }
    }

    private long number(Map<String, Object> values, String key) {
        Object value = values.get(key);
        return value instanceof Number number ? number.longValue() : 0;
    }

    private String subject(JwtAuthenticationToken authentication) {
        String value = authentication == null ? null : authentication.getToken().getSubject();
        if (value == null || value.isBlank()) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        return value;
    }

    private record EnrollmentRow(String id, String courseId, String status, Instant updatedAt) {}
    public record CourseProgress(String courseId, String courseTitle, String enrollmentStatus,
                                 long totalLessons, long completedLessons, Integer completionPercentage,
                                 Instant lastActivity) {}
    public record AttendanceItem(LocalDate date, String courseId, String courseTitle,
                                 String classroomTitle, String status) {}
    public record CertificateItem(String courseTitle, String serialNumber, Instant issuedAt) {}
    public record GradeSummary(String courseId, String courseTitle, long assessmentCount,
                               long earnedPoints, long totalPoints, BigDecimal percentage) {}
    public record GuardianOverview(long totalCourses, long completedCourses, long activeCourses,
                                   long attendanceTotal, long presentCount, long absentCount,
                                   long lateCount, long excusedCount, long certificateCount,
                                   List<CourseProgress> progress, List<AttendanceItem> recentAttendance,
                                   List<CertificateItem> certificates, List<GradeSummary> grades) {}
}
