package io.prouzal.notification.application;

import io.prouzal.notification.infrastructure.persistence.entity.NotificationEntity;
import io.prouzal.notification.infrastructure.persistence.repository.NotificationRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class NotificationClaimServiceTest {
    private final NotificationRepository repository = mock(NotificationRepository.class);
    private final NotificationClaimService service = new NotificationClaimService(repository);

    @Test
    void recoversExpiredClaimsAndClaimsDueNotificationsInBoundedBatch() {
        Instant now = Instant.parse("2026-12-25T10:00:00Z");
        var notification = NotificationEntity.pending("learner-1", "EMAIL", "welcome", "{}", "key-1", now);
        when(repository.lockDue(eq(now), any(PageRequest.class))).thenReturn(List.of(notification));

        var tasks = service.claimBatch(now, 500);

        assertThat(tasks).hasSize(1);
        assertThat(tasks.getFirst().id()).isEqualTo(notification.getId());
        assertThat(tasks.getFirst().recipientSubject()).isEqualTo("learner-1");
        assertThat(tasks.getFirst().claimToken()).isNotBlank();
        assertThat(notification.getClaimToken()).isEqualTo(tasks.getFirst().claimToken());
        assertThat(notification.getStatus().name()).isEqualTo("SENDING");
        verify(repository).recoverStaleClaims(now.minusSeconds(300), now);
        verify(repository).lockDue(eq(now), eq(PageRequest.of(0, 50)));
    }

    @Test
    void marksDeliverySuccessAndFailureThroughNotificationAggregate() {
        Instant now = Instant.parse("2026-12-25T10:00:00Z");
        var sent = NotificationEntity.pending("learner-1", "EMAIL", "welcome", "{}", "key-1", now);
        sent.markSending(now);
        when(repository.completeClaim(eq("sent"), anyString(), eq(now))).thenReturn(1);
        assertThat(service.markSent("sent", sent.getClaimToken(), now)).isTrue();
        assertThat(sent.getStatus().name()).isEqualTo("SENT");

        var failed = NotificationEntity.pending("learner-1", "EMAIL", "welcome", "{}", "key-2", now);
        failed.markSending(now);
        when(repository.failClaim(eq("failed"), anyString(), eq("SMTP unavailable"), eq(now.plusSeconds(30)))).thenReturn(1);
        assertThat(service.markFailed("failed", failed.getClaimToken(), "SMTP unavailable", now.plusSeconds(30), now)).isTrue();
        assertThat(failed.getStatus().name()).isEqualTo("FAILED");
        assertThat(failed.getLastError()).isNull();
        verify(repository).completeClaim(eq("sent"), eq(sent.getClaimToken()), eq(now));
        verify(repository).failClaim(eq("failed"), eq(failed.getClaimToken()), eq("SMTP unavailable"), eq(now.plusSeconds(30)));
    }
}
