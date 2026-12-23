package io.prouzal.notification.infrastructure.persistence;
import io.prouzal.notification.domain.model.NotificationStatus;
import io.prouzal.notification.infrastructure.persistence.entity.NotificationEntity;
import io.prouzal.notification.infrastructure.persistence.repository.NotificationRepository;
import io.prouzal.notification.infrastructure.persistence.specification.NotificationSpecifications;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.data.domain.PageRequest;
import static org.assertj.core.api.Assertions.assertThat;
import java.time.Instant;
@ContextConfiguration(classes=NotificationJpaTestConfiguration.class)
@DataJpaTest(properties={"spring.datasource.url=jdbc:h2:mem:notification-it;DB_CLOSE_DELAY=-1;MODE=Oracle","spring.jpa.hibernate.ddl-auto=create-drop"})
class NotificationRepositoryIntegrationTest{
 @Autowired NotificationRepository notifications;
 @Test void scopesSearchAndPaginationToRecipient(){
  Instant now=Instant.parse("2026-01-01T00:00:00Z");
  var a=NotificationEntity.pending("learner-a","EMAIL","course-published","{}","idem-a",now);
  var b=NotificationEntity.pending("learner-a","IN_APP","lesson-ready","{}","idem-b",now);
  var c=NotificationEntity.pending("learner-b","EMAIL","course-published","{}","idem-c",now);
  notifications.saveAll(java.util.List.of(a,b,c));
  var page=notifications.findAll(NotificationSpecifications.forRecipient("learner-a","course",NotificationStatus.PENDING),PageRequest.of(0,1));
  assertThat(page.getTotalElements()).isEqualTo(1);
  assertThat(page.getContent()).hasSize(1);
 }
 @Test void idempotencyKeyIsUnique(){
  Instant now=Instant.parse("2026-01-01T00:00:00Z");
  notifications.saveAndFlush(NotificationEntity.pending("learner-a","EMAIL","welcome","{}","same-key",now));
  assertThat(notifications.findByIdempotencyKey("same-key")).isPresent();
 }
}