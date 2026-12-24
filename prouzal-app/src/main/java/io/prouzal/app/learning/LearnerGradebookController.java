package io.prouzal.app.learning;

import io.prouzal.catalog.api.dto.CourseResponse;
import io.prouzal.catalog.application.CourseCatalogService;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/me/gradebook")
@PreAuthorize("isAuthenticated()")
public class LearnerGradebookController {
    private static final int ORACLE_IN_LIMIT = 900;

    private final JdbcTemplate jdbc;
    private final CourseCatalogService catalog;

    public LearnerGradebookController(JdbcTemplate jdbc, CourseCatalogService catalog) {
        this.jdbc = jdbc;
        this.catalog = catalog;
    }

    @GetMapping
    public GradebookPage getGradebook(@RequestParam(required = false) String q,
                                      @RequestParam(defaultValue = "0") int page,
                                      @RequestParam(defaultValue = "10") int size,
                                      JwtAuthenticationToken authentication) {
        if (page < 0 || size < 1 || size > 50) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid page or size");
        }
        String subject = authentication == null ? null : authentication.getToken().getSubject();
        if (subject == null || subject.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
        String term = q == null ? "" : q.trim();
        if (term.length() > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Search term must not exceed 100 characters");
        }

        List<String> matchingCourseIds = null;
        Map<String, String> courseTitles = new LinkedHashMap<>();
        if (!term.isEmpty()) {
            List<String> enrolledCourseIds = jdbc.queryForList(
                    "SELECT COURSE_ID FROM LEARNING_ENROLLMENTS "
                            + "WHERE LEARNER_SUBJECT=? AND STATUS<>'CANCELLED'",
                    String.class, subject);
            if (enrolledCourseIds.isEmpty()) {
                return emptyPage(page, size);
            }
            List<CourseResponse> matchingCourses = catalog.findSummariesByIds(enrolledCourseIds, term);
            if (matchingCourses.isEmpty()) {
                return emptyPage(page, size);
            }
            matchingCourseIds = matchingCourses.stream().map(CourseResponse::id).distinct().toList();
            matchingCourses.forEach(course -> courseTitles.put(course.id(), course.title()));
        }

        String courseFilter = matchingCourseIds == null ? ""
                : " AND (" + inPredicate("e.COURSE_ID", matchingCourseIds.size()) + ")";
        List<Object> countArgs = new ArrayList<>();
        countArgs.add(subject);
        if (matchingCourseIds != null) countArgs.addAll(matchingCourseIds);
        Long total = jdbc.queryForObject(
                "SELECT COUNT(*) FROM LEARNING_ENROLLMENTS e "
                        + "WHERE e.LEARNER_SUBJECT=? AND e.STATUS<>'CANCELLED'" + courseFilter,
                Long.class, countArgs.toArray());
        long totalElements = total == null ? 0 : total;
        if (totalElements == 0) {
            return emptyPage(page, size);
        }

        String sql = "WITH my_courses AS ("
                + " SELECT e.COURSE_ID,e.STATUS ENROLLMENT_STATUS,e.UPDATED_AT"
                + " FROM LEARNING_ENROLLMENTS e"
                + " WHERE e.LEARNER_SUBJECT=? AND e.STATUS<>'CANCELLED'" + courseFilter
                + "), homework_stats AS ("
                + " SELECT h.COURSE_ID,COUNT(s.ID) SUBMISSION_COUNT,"
                + " COUNT(CASE WHEN s.SCORE IS NOT NULL AND s.MAX_SCORE IS NOT NULL THEN 1 END) GRADED_COUNT,"
                + " NVL(SUM(CASE WHEN s.SCORE IS NOT NULL AND s.MAX_SCORE IS NOT NULL THEN s.SCORE ELSE 0 END),0) EARNED_SCORE,"
                + " NVL(SUM(CASE WHEN s.SCORE IS NOT NULL AND s.MAX_SCORE IS NOT NULL THEN s.MAX_SCORE ELSE 0 END),0) MAX_SCORE,"
                + " CASE WHEN SUM(CASE WHEN s.SCORE IS NOT NULL AND s.MAX_SCORE IS NOT NULL THEN s.MAX_SCORE ELSE 0 END)>0"
                + " THEN ROUND(SUM(CASE WHEN s.SCORE IS NOT NULL AND s.MAX_SCORE IS NOT NULL THEN s.SCORE ELSE 0 END)*100/"
                + " SUM(CASE WHEN s.SCORE IS NOT NULL AND s.MAX_SCORE IS NOT NULL THEN s.MAX_SCORE ELSE 0 END),2) END PERCENTAGE"
                + " FROM SCHOOL_HOMEWORK h LEFT JOIN SCHOOL_HOMEWORK_SUBMISSIONS s ON s.HOMEWORK_ID=h.ID AND s.LEARNER_SUBJECT=?"
                + " GROUP BY h.COURSE_ID"
                + "), ranked_attempts AS ("
                + " SELECT ass.COURSE_ID,a.ASSESSMENT_ID,a.EARNED_POINTS,a.TOTAL_POINTS,"
                + " ROW_NUMBER() OVER (PARTITION BY a.ASSESSMENT_ID ORDER BY a.SCORE_PERCENT DESC,a.SUBMITTED_AT DESC,a.ID DESC) RN"
                + " FROM ASSESSMENT_ATTEMPTS a JOIN ASSESSMENTS ass ON ass.ID=a.ASSESSMENT_ID"
                + " WHERE a.LEARNER_SUBJECT=? AND a.STATUS='SUBMITTED'"
                + "), assessment_stats AS ("
                + " SELECT COURSE_ID,COUNT(*) ASSESSMENT_COUNT,SUM(EARNED_POINTS) EARNED_POINTS,SUM(TOTAL_POINTS) TOTAL_POINTS,"
                + " CASE WHEN SUM(TOTAL_POINTS)>0 THEN ROUND(SUM(EARNED_POINTS)*100/SUM(TOTAL_POINTS),2) END PERCENTAGE"
                + " FROM ranked_attempts WHERE RN=1 GROUP BY COURSE_ID"
                + ") SELECT mc.COURSE_ID,mc.ENROLLMENT_STATUS,mc.UPDATED_AT,"
                + " NVL(hs.SUBMISSION_COUNT,0) SUBMISSION_COUNT,NVL(hs.GRADED_COUNT,0) GRADED_COUNT,"
                + " NVL(hs.EARNED_SCORE,0) EARNED_SCORE,NVL(hs.MAX_SCORE,0) MAX_SCORE,hs.PERCENTAGE,"
                + " NVL(ast.ASSESSMENT_COUNT,0) ASSESSMENT_COUNT,NVL(ast.EARNED_POINTS,0) ASSESSMENT_EARNED_POINTS,"
                + " NVL(ast.TOTAL_POINTS,0) ASSESSMENT_TOTAL_POINTS,ast.PERCENTAGE ASSESSMENT_PERCENTAGE"
                + " FROM my_courses mc LEFT JOIN homework_stats hs ON hs.COURSE_ID=mc.COURSE_ID"
                + " LEFT JOIN assessment_stats ast ON ast.COURSE_ID=mc.COURSE_ID"
                + " ORDER BY mc.UPDATED_AT DESC,mc.COURSE_ID OFFSET ? ROWS FETCH NEXT ? ROWS ONLY";

        List<Object> parameters = new ArrayList<>();
        parameters.add(subject);
        if (matchingCourseIds != null) parameters.addAll(matchingCourseIds);
        parameters.add(subject);
        parameters.add(subject);
        parameters.add((long) page * size);
        parameters.add(size);
        List<CourseGrade> rawItems = jdbc.query(sql, (rs, row) -> {
            var updatedAt = rs.getTimestamp("UPDATED_AT");
            return new CourseGrade(rs.getString("COURSE_ID"), null, rs.getString("ENROLLMENT_STATUS"),
                    rs.getLong("SUBMISSION_COUNT"), rs.getLong("GRADED_COUNT"),
                    rs.getBigDecimal("EARNED_SCORE"), rs.getBigDecimal("MAX_SCORE"), rs.getBigDecimal("PERCENTAGE"),
                    rs.getLong("ASSESSMENT_COUNT"), rs.getLong("ASSESSMENT_EARNED_POINTS"),
                    rs.getLong("ASSESSMENT_TOTAL_POINTS"), rs.getBigDecimal("ASSESSMENT_PERCENTAGE"),
                    updatedAt == null ? null : updatedAt.toInstant());
        }, parameters.toArray());

        if (!rawItems.isEmpty()) {
            List<String> pageCourseIds = rawItems.stream().map(CourseGrade::courseId).distinct().toList();
            catalog.findSummariesByIds(pageCourseIds, "")
                    .forEach(course -> courseTitles.put(course.id(), course.title()));
        }
        List<CourseGrade> items = rawItems.stream().map(item -> new CourseGrade(
                item.courseId(), courseTitles.getOrDefault(item.courseId(), item.courseId()),
                item.enrollmentStatus(), item.homeworkSubmissionCount(), item.homeworkGradedCount(),
                item.homeworkEarnedScore(), item.homeworkMaxScore(), item.homeworkPercentage(),
                item.assessmentCount(), item.assessmentEarnedPoints(), item.assessmentTotalPoints(),
                item.assessmentPercentage(), item.updatedAt())).toList();

        int totalPages = (int) Math.ceil((double) totalElements / size);
        return new GradebookPage(items, page, size, totalElements, totalPages);
    }

    private String inPredicate(String column, int valueCount) {
        List<String> groups = new ArrayList<>();
        for (int remaining = valueCount; remaining > 0; remaining -= ORACLE_IN_LIMIT) {
            groups.add(column + " IN (" + placeholders(Math.min(remaining, ORACLE_IN_LIMIT)) + ")");
        }
        return String.join(" OR ", groups);
    }

    private String placeholders(int count) {
        return String.join(",", java.util.Collections.nCopies(count, "?"));
    }

    private GradebookPage emptyPage(int page, int size) {
        return new GradebookPage(List.of(), page, size, 0, 0);
    }

    public record CourseGrade(String courseId, String courseTitle, String enrollmentStatus,
                              long homeworkSubmissionCount, long homeworkGradedCount,
                              BigDecimal homeworkEarnedScore, BigDecimal homeworkMaxScore,
                              BigDecimal homeworkPercentage, long assessmentCount,
                              long assessmentEarnedPoints, long assessmentTotalPoints,
                              BigDecimal assessmentPercentage, Instant updatedAt) {}

    public record GradebookPage(List<CourseGrade> items, int page, int size,
                                long totalElements, int totalPages) {}
}