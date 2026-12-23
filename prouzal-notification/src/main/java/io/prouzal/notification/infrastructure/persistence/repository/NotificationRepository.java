package io.prouzal.notification.infrastructure.persistence.repository;
import io.prouzal.notification.domain.model.NotificationStatus;
import io.prouzal.notification.infrastructure.persistence.entity.NotificationEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
public interface NotificationRepository extends JpaRepository<NotificationEntity,String>,JpaSpecificationExecutor<NotificationEntity>{
 Optional<NotificationEntity> findByIdAndRecipientSubject(String id,String recipientSubject);
 Optional<NotificationEntity> findByIdempotencyKey(String idempotencyKey);
 List<NotificationEntity> findTop100ByStatusAndNextAttemptAtLessThanEqualOrderByCreatedAtAsc(NotificationStatus status,Instant now);
}
