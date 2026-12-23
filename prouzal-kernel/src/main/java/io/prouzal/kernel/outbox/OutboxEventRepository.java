package io.prouzal.kernel.outbox;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.time.Instant;
import java.util.List;
public interface OutboxEventRepository extends JpaRepository<OutboxEventEntity,String>{
 @Lock(LockModeType.PESSIMISTIC_WRITE)
 @Query("select e from OutboxEventEntity e where e.status = io.prouzal.kernel.outbox.OutboxStatus.PENDING and (e.nextAttemptAt is null or e.nextAttemptAt <= :now) order by e.createdAt asc")
 List<OutboxEventEntity> lockPending(@Param("now") Instant now,org.springframework.data.domain.Pageable pageable);
}
