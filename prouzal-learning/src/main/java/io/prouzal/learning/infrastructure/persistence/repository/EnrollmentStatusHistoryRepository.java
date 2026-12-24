package io.prouzal.learning.infrastructure.persistence.repository;

import io.prouzal.learning.infrastructure.persistence.entity.EnrollmentStatusHistoryEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface EnrollmentStatusHistoryRepository extends JpaRepository<EnrollmentStatusHistoryEntity, String> {
    interface DailyStatusTransition {
        String getEventDate();
        long getActivatedCount();
        long getCompletedCount();
        long getCancelledCount();
    }

    /**
     * Oracle-native day grouping. ACTIVE includes first activation and later reactivation.
     */
    @Query(value = """
            SELECT TO_CHAR(SYS_EXTRACT_UTC(EFFECTIVE_AT), 'YYYY-MM-DD') AS "eventDate",
                   SUM(CASE WHEN STATUS = 'ACTIVE' THEN 1 ELSE 0 END) AS "activatedCount",
                   SUM(CASE WHEN STATUS = 'COMPLETED' THEN 1 ELSE 0 END) AS "completedCount",
                   SUM(CASE WHEN STATUS = 'CANCELLED' THEN 1 ELSE 0 END) AS "cancelledCount"
              FROM LEARNING_ENROLLMENT_STATUS_HISTORY
             WHERE EFFECTIVE_AT >= :fromInstant
               AND EFFECTIVE_AT < :toInstant
             GROUP BY TO_CHAR(SYS_EXTRACT_UTC(EFFECTIVE_AT), 'YYYY-MM-DD')
             ORDER BY "eventDate"
            """, nativeQuery = true)
    List<DailyStatusTransition> summarizeDailyTransitions(@Param("fromInstant") Instant from,
                                                           @Param("toInstant") Instant to);
}
