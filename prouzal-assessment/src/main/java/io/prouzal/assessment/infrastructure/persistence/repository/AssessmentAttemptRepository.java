package io.prouzal.assessment.infrastructure.persistence.repository;

import io.prouzal.assessment.domain.model.AttemptStatus;
import io.prouzal.assessment.infrastructure.persistence.entity.AssessmentAttemptEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import io.prouzal.assessment.infrastructure.persistence.entity.AssessmentEntity;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface AssessmentAttemptRepository extends JpaRepository<AssessmentAttemptEntity,String> {
    interface OfferingPerformanceProjection {
        String getOfferingId();
        long getAssessmentCount();
        long getParticipantCount();
        long getBestAttemptCount();
        long getPassedAttemptCount();
        java.math.BigDecimal getAverageScorePercent();
    }

    @Query(value = """
            SELECT ranked.OFFERING_ID AS "offeringId",
                   COUNT(DISTINCT ranked.ASSESSMENT_ID) AS "assessmentCount",
                   COUNT(DISTINCT ranked.LEARNER_SUBJECT) AS "participantCount",
                   COUNT(*) AS "bestAttemptCount",
                   SUM(CASE WHEN ranked.SCORE_PERCENT >= ranked.PASSING_SCORE_PERCENT THEN 1 ELSE 0 END) AS "passedAttemptCount",
                   AVG(ranked.SCORE_PERCENT) AS "averageScorePercent"
              FROM (
                    SELECT a.OFFERING_ID,
                           a.ASSESSMENT_ID,
                           a.LEARNER_SUBJECT,
                           a.SCORE_PERCENT,
                           ass.PASSING_SCORE_PERCENT,
                           ROW_NUMBER() OVER (
                               PARTITION BY a.OFFERING_ID, a.LEARNER_SUBJECT, a.ASSESSMENT_ID
                               ORDER BY a.SCORE_PERCENT DESC, a.SUBMITTED_AT DESC, a.ID DESC
                           ) AS ATTEMPT_RANK
                      FROM ASSESSMENT_ATTEMPTS a
                      JOIN ASSESSMENTS ass ON ass.ID = a.ASSESSMENT_ID
                     WHERE a.STATUS = 'SUBMITTED'
                       AND a.OFFERING_ID IS NOT NULL
                       AND a.SUBMITTED_AT >= :from
                       AND a.SUBMITTED_AT < :to
                   ) ranked
             WHERE ranked.ATTEMPT_RANK = 1
             GROUP BY ranked.OFFERING_ID
             ORDER BY ranked.OFFERING_ID
            """, nativeQuery = true)
    List<OfferingPerformanceProjection> summarizeOfferingPerformance(@Param("from") Instant from,
                                                                       @Param("to") Instant to);

    interface CoursePerformanceProjection {
        String getCourseId();
        long getAssessmentCount();
        long getBestAttemptCount();
        long getPassedAttemptCount();
        java.math.BigDecimal getAverageScorePercent();
    }

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<AssessmentAttemptEntity> findByIdAndLearnerSubject(String id,String learnerSubject);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query(value = """
            SELECT a.*
              FROM ASSESSMENT_ATTEMPTS a
             WHERE a.ID IN (
                   SELECT expired.ID
                     FROM (
                           SELECT ID
                             FROM ASSESSMENT_ATTEMPTS
                            WHERE STATUS = :status
                              AND EXPIRES_AT <= :deadline
                            ORDER BY EXPIRES_AT ASC
                          ) expired
                    WHERE ROWNUM <= 100
             )
             ORDER BY a.EXPIRES_AT ASC
            """, nativeQuery = true)
    List<AssessmentAttemptEntity> findTop100ByStatusAndExpiresAtLessThanEqualOrderByExpiresAtAsc(
            @Param("status") String status, @Param("deadline") Instant deadline);
    long countByLearnerSubjectAndAssessmentId(String learnerSubject,String assessmentId);
    Page<AssessmentAttemptEntity> findAllByLearnerSubject(String learnerSubject,Pageable pageable);
    List<AssessmentAttemptEntity> findAllByLearnerSubjectAndStatus(String learnerSubject, AttemptStatus status);

    @Query("select a from AssessmentAttemptEntity a, AssessmentEntity ass where a.assessmentId = ass.id and a.learnerSubject in :learners and a.status = :status and ass.courseId in :courses")
    List<AssessmentAttemptEntity> findTeacherGradeAttempts(@Param("learners") List<String> learnerSubjects,
                                                           @Param("status") AttemptStatus status,
                                                           @Param("courses") List<String> courseIds);

    /**
     * Best submitted attempt per learner and assessment, limited to attempts submitted
     * in the requested interval. The aggregation remains inside Assessment and returns
     * course-level metrics only; learner subjects never leave this repository.
     */
    @Query(value = """
            SELECT ranked.COURSE_ID AS "courseId",
                   COUNT(DISTINCT ranked.ASSESSMENT_ID) AS "assessmentCount",
                   COUNT(*) AS "bestAttemptCount",
                   SUM(CASE WHEN ranked.SCORE_PERCENT >= ranked.PASSING_SCORE_PERCENT THEN 1 ELSE 0 END) AS "passedAttemptCount",
                   AVG(ranked.SCORE_PERCENT) AS "averageScorePercent"
              FROM (
                    SELECT ass.COURSE_ID,
                           a.ASSESSMENT_ID,
                           a.LEARNER_SUBJECT,
                           a.SCORE_PERCENT,
                           ass.PASSING_SCORE_PERCENT,
                           ROW_NUMBER() OVER (
                               PARTITION BY a.LEARNER_SUBJECT, a.ASSESSMENT_ID
                               ORDER BY a.SCORE_PERCENT DESC, a.SUBMITTED_AT DESC, a.ID DESC
                           ) AS ATTEMPT_RANK
                      FROM ASSESSMENT_ATTEMPTS a
                      JOIN ASSESSMENTS ass ON ass.ID = a.ASSESSMENT_ID
                     WHERE a.STATUS = 'SUBMITTED'
                       AND a.SUBMITTED_AT >= :from
                       AND a.SUBMITTED_AT < :to
                   ) ranked
             WHERE ranked.ATTEMPT_RANK = 1
             GROUP BY ranked.COURSE_ID
             ORDER BY ranked.COURSE_ID
            """, nativeQuery = true)
    List<CoursePerformanceProjection> summarizeCoursePerformance(@Param("from") Instant from,
                                                                   @Param("to") Instant to);
}
