package io.prouzal.notification.application;

import io.prouzal.notification.domain.model.NotificationStatus;
import io.prouzal.notification.infrastructure.persistence.entity.NotificationEntity;
import io.prouzal.notification.infrastructure.persistence.repository.NotificationRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class NotificationInboxServiceTest {
    private static final Instant NOW = Instant.parse("2026-12-25T10:00:00Z");
    private final NotificationRepository repository = mock(NotificationRepository.class);
    private final NotificationInboxService service = new NotificationInboxService(
            repository, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void listsOnlyTheAuthenticatedRecipientsNotificationsAndReturnsUnreadCount() {
        var notification = NotificationEntity.pending("learner-1", "IN_APP", "welcome",
                "{\"message\":\"hello\"}", "key-1", NOW);
        notification.markSending(NOW);
        notification.markSent(NOW);
        when(repository.findByRecipientSubjectOrderByCreatedAtDesc(eq("learner-1"), any()))
                .thenReturn(new PageImpl<>(List.of(notification), PageRequest.of(0, 20), 1));
        when(repository.countByRecipientSubjectAndStatus("learner-1", NotificationStatus.SENT)).thenReturn(1L);

        var result = service.list("learner-1", 0, 20, false);

        assertThat(result.items()).hasSize(1);
        assertThat(result.items().getFirst().payload()).contains("hello");
        assertThat(result.unreadCount()).isEqualTo(1);
        verify(repository).findByRecipientSubjectOrderByCreatedAtDesc(eq("learner-1"),
                eq(PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "createdAt")
                        .and(Sort.by(Sort.Direction.ASC, "id")))));
        verify(repository, never()).findByRecipientSubjectOrderByCreatedAtDesc(eq("learner-2"), any());
    }

    @Test
    void markReadCannotCrossRecipientBoundaryAndUsesInjectedClock() {
        var notification = NotificationEntity.pending("learner-1", "IN_APP", "welcome", "{}", "key-1", NOW);
        notification.markSending(NOW);
        notification.markSent(NOW);
        when(repository.findByIdAndRecipientSubject("notification-id", "learner-1"))
                .thenReturn(Optional.of(notification));

        var result = service.markRead("notification-id", "learner-1");

        assertThat(result.status()).isEqualTo("READ");
        assertThat(result.readAt()).isEqualTo(NOW);
        assertThatThrownBy(() -> service.markRead("notification-id", "learner-2"))
                .isInstanceOf(NoSuchElementException.class);
        verify(repository).findByIdAndRecipientSubject("notification-id", "learner-2");
    }

    @Test
    void validatesPaginationAndMarksOnlyTheCurrentRecipientRead() {
        assertThatThrownBy(() -> service.list("learner-1", 0, 101, false))
                .isInstanceOf(IllegalArgumentException.class);
        when(repository.markAllRead("learner-1", NOW)).thenReturn(3);
        assertThat(service.markAllRead("learner-1")).isEqualTo(3);
        verify(repository).markAllRead("learner-1", NOW);
    }
}
