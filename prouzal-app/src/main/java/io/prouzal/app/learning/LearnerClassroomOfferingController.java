package io.prouzal.app.learning;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/me/learning")
@PreAuthorize("hasRole('LEARNER')")
public class LearnerClassroomOfferingController {
    private final JdbcTemplate jdbc;

    public LearnerClassroomOfferingController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Lists only active offerings for the requested course where the caller is
     * currently enrolled as a learner in the classroom roster.
     */
    @GetMapping("/offerings")
    public List<AvailableOffering> offerings(@RequestParam String courseId,
                                              JwtAuthenticationToken authentication) {
        validateId(courseId);
        String subject = authentication == null ? null : authentication.getToken().getSubject();
        if (subject == null || subject.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Learner identity is missing");
        }
        return jdbc.query("""
                SELECT o.ID, o.CLASSROOM_ID, c.TITLE, c.GRADE_CODE, y.TITLE AS ACADEMIC_YEAR_TITLE, o.COURSE_ID, o.STARTED_AT
                  FROM SCHOOL_CLASSROOM_OFFERINGS o
                  JOIN SCHOOL_CLASSROOMS c ON c.ID=o.CLASSROOM_ID
                  JOIN SCHOOL_ACADEMIC_YEARS y ON y.ID=c.ACADEMIC_YEAR_ID
                  JOIN SCHOOL_CLASSROOM_MEMBERS m ON m.CLASSROOM_ID=o.CLASSROOM_ID
                 WHERE o.COURSE_ID=? AND o.STATUS='ACTIVE'
                   AND m.USER_SUBJECT=? AND m.MEMBER_ROLE='LEARNER'
                 ORDER BY y.STARTS_ON DESC, c.GRADE_CODE, c.TITLE, o.ID
                 FETCH FIRST 100 ROWS ONLY
                """, (r,n) -> new AvailableOffering(
                r.getString("ID"), r.getString("CLASSROOM_ID"), r.getString("TITLE"),
                r.getString("GRADE_CODE"), r.getString("ACADEMIC_YEAR_TITLE"), r.getString("COURSE_ID"),
                r.getTimestamp("STARTED_AT").toInstant()), courseId, subject);
    }

    private void validateId(String value) {
        try {
            UUID.fromString(value);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
    }

    public record AvailableOffering(String offeringId, String classroomId, String classroomTitle,
                                    String gradeCode, String academicYearTitle, String courseId,
                                    Instant startedAt) {}
}
