package io.prouzal.notification.infrastructure.persistence.repository;

import io.prouzal.notification.domain.model.NotificationStatus;
import io.prouzal.notification.infrastructure.persistence.entity.NotificationEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface NotificationRepository extends JpaRepository<NotificationEntity,String>,JpaSpecificationExecutor<NotificationEntity>{
 Optional<NotificationEntity> findByIdAndRecipientSubject(String id,String recipientSubject);
 Optional<NotificationEntity> findByIdempotencyKey(String idempotencyKey);
 Page<NotificationEntity> findByRecipientSubjectOrderByCreatedAtDesc(String subject, Pageable pageable);
 Page<NotificationEntity> findByRecipientSubjectAndStatusOrderByCreatedAtDesc(String subject, NotificationStatus status, Pageable pageable);
 long countByRecipientSubjectAndStatus(String subject, NotificationStatus status);

 @Lock(LockModeType.PESSIMISTIC_WRITE)
 @Query("select n from NotificationEntity n where (n.status = io.prouzal.notification.domain.model.NotificationStatus.PENDING and n.nextAttemptAt is null) or (n.status = io.prouzal.notification.domain.model.NotificationStatus.FAILED and n.nextAttemptAt is not null and n.nextAttemptAt <= :now) order by n.createdAt asc, n.id asc")
 List<NotificationEntity> lockDue(@Param("now") Instant now, Pageable pageable);

 @Modifying
 @Query("update NotificationEntity n set n.status=io.prouzal.notification.domain.model.NotificationStatus.FAILED, n.nextAttemptAt=:now, n.claimedAt=null, n.claimToken=null, n.lastError='Delivery claim expired', n.version=n.version+1 where n.status=io.prouzal.notification.domain.model.NotificationStatus.SENDING and n.claimedAt < :cutoff")
 int recoverStaleClaims(@Param("cutoff") Instant cutoff, @Param("now") Instant now);

 @Modifying
 @Query("update NotificationEntity n set n.status=io.prouzal.notification.domain.model.NotificationStatus.SENT, n.sentAt=:now, n.nextAttemptAt=null, n.claimedAt=null, n.claimToken=null, n.lastError=null, n.version=n.version+1 where n.id=:id and n.status=io.prouzal.notification.domain.model.NotificationStatus.SENDING and n.claimToken=:claimToken")
 int completeClaim(@Param("id") String id, @Param("claimToken") String claimToken, @Param("now") Instant now);

 @Modifying
 @Query("update NotificationEntity n set n.status=io.prouzal.notification.domain.model.NotificationStatus.FAILED, n.attempts=n.attempts+1, n.lastError=:reason, n.nextAttemptAt=:retryAt, n.claimedAt=null, n.claimToken=null, n.version=n.version+1 where n.id=:id and n.status=io.prouzal.notification.domain.model.NotificationStatus.SENDING and n.claimToken=:claimToken")
 int failClaim(@Param("id") String id, @Param("claimToken") String claimToken, @Param("reason") String reason, @Param("retryAt") Instant retryAt);

 @Modifying
 @Query("update NotificationEntity n set n.status=io.prouzal.notification.domain.model.NotificationStatus.READ, n.readAt=:now, n.version=n.version+1 where n.recipientSubject=:subject and n.status=io.prouzal.notification.domain.model.NotificationStatus.SENT")
 int markAllRead(@Param("subject") String subject, @Param("now") Instant now);
}
