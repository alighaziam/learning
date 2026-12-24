package io.prouzal.app.learning;

import io.prouzal.learning.application.port.ClassroomOfferingAccess;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class AcademicClassroomOfferingAccess implements ClassroomOfferingAccess {
    private final JdbcTemplate jdbc;

    public AcademicClassroomOfferingAccess(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean canEnroll(String learnerSubject, String courseId, String offeringId) {
        try {
            // Lock both the active offering and learner roster row until the enrollment
            // transaction commits, preventing a concurrent class removal/course close.
            jdbc.queryForObject("""
                    SELECT o.ID
                      FROM SCHOOL_CLASSROOM_OFFERINGS o
                      JOIN SCHOOL_CLASSROOM_MEMBERS m
                        ON m.CLASSROOM_ID=o.CLASSROOM_ID
                     WHERE o.ID=? AND o.COURSE_ID=? AND o.STATUS='ACTIVE'
                       AND m.USER_SUBJECT=? AND m.MEMBER_ROLE='LEARNER'
                     FOR UPDATE OF o.ID, m.ID
                    """, String.class, offeringId, courseId, learnerSubject);
            return true;
        } catch (org.springframework.dao.EmptyResultDataAccessException ex) {
            return false;
        }
    }
}
