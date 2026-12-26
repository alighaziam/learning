package io.prouzal.notification.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.prouzal.kernel.outbox.OutboxService;
import io.prouzal.notification.infrastructure.persistence.entity.NotificationEntity;
import io.prouzal.notification.infrastructure.persistence.repository.NotificationRepository;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class NotificationCommandServiceTest {
    private final NotificationRepository repository = mock(NotificationRepository.class);
    private final OutboxService outbox = mock(OutboxService.class);
    private final NotificationCommandService service =
            new NotificationCommandService(repository, outbox, new ObjectMapper());

    @Test
    void createsNotificationAndOutboxEventInOneCommand() {
        when(repository.findByIdempotencyKey("assignment-1")).thenReturn(Optional.empty());
        when(repository.save(any(NotificationEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));

        String id = service.requestInApp("learner-1", "assignment-created",
                "New assignment", "Please review your assignment", "assignment-1");

        assertThat(id).isNotBlank();
        verify(repository).save(argThat(notification ->
                notification.getRecipientSubject().equals("learner-1")
                        && notification.getChannel().equals("IN_APP")
                        && notification.getPayload().contains("New assignment")));
        verify(outbox).append(eq("NOTIFICATION"), eq(id), eq("notification.requested"), argThat(payload ->
                payload.contains(id) && payload.contains("learner-1")));
    }

    @Test
    void reusesExistingIdempotencyKeyWithoutPublishingAnotherEvent() {
        var existing = NotificationEntity.pending("learner-1", "EMAIL", "welcome", "{}", "key-1", Instant.now());
        when(repository.findByIdempotencyKey("key-1")).thenReturn(Optional.of(existing));

        String id = service.request("learner-1", "EMAIL", "welcome", "{}", "key-1");

        assertThat(id).isEqualTo(existing.getId());
        verify(repository, never()).save(any());
        verifyNoInteractions(outbox);
    }

    @Test
    void manuallyRequeuesTerminalFailureWithoutLosingAttemptHistory() {
        var failed = NotificationEntity.pending("learner-1", "EMAIL", "welcome", "{}", "key-retry", Instant.now());
        failed.markSending(Instant.now());
        failed.markFailed("SMTP unavailable", null);
        when(repository.findById(failed.getId())).thenReturn(Optional.of(failed));
        when(repository.save(failed)).thenReturn(failed);

        service.retryTerminalFailure(failed.getId());

        assertThat(failed.getStatus()).isEqualTo(io.prouzal.notification.domain.model.NotificationStatus.PENDING);
        assertThat(failed.getAttempts()).isEqualTo(1);
        verify(repository).save(failed);
    }

    @Test
    void rejectsRetryForUnknownNotification() {
        when(repository.findById("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.retryTerminalFailure("missing"))
                .isInstanceOf(java.util.NoSuchElementException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void validatesPersistedNotificationBeforeAcknowledgingEvent() {
        var existing = NotificationEntity.pending("learner-1", "EMAIL", "welcome", "payload", "key-2", Instant.now());
        when(repository.findById(existing.getId())).thenReturn(Optional.of(existing));

        assertThat(service.matchesPersistedNotification(existing.getId(), "learner-1",
                "EMAIL", "welcome", "payload")).isTrue();
        assertThat(service.matchesPersistedNotification(existing.getId(), "other",
                "EMAIL", "welcome", "payload")).isFalse();
        assertThatThrownBy(() -> service.matchesPersistedNotification("missing", "learner-1",
                "EMAIL", "welcome", "payload")).isInstanceOf(java.util.NoSuchElementException.class);
    }
}
