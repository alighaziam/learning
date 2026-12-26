package io.prouzal.notification.application;

import io.prouzal.notification.domain.model.NotificationStatus;
import io.prouzal.notification.infrastructure.persistence.entity.NotificationEntity;
import io.prouzal.notification.infrastructure.persistence.repository.NotificationRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AdminNotificationQueryServiceTest {

    @Test
    void mapsAdminNotificationRowsAndPageMetadata() {
        var repository = mock(NotificationRepository.class);
        var now = Instant.parse("2026-12-25T10:00:00Z");
        var notification = NotificationEntity.pending("learner-1", "IN_APP",
                "course.published", "{}", "key-1", now);
        notification.markSending(now);
        notification.markFailed("temporary", now.plusSeconds(60));
        when(repository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(notification), Pageable.ofSize(20), 1));

        var result = new AdminNotificationQueryService(repository)
                .search(0, 20, NotificationStatus.FAILED, "course");

        assertThat(result.getContent()).hasSize(1);
        var row = result.getContent().get(0);
        assertThat(row.recipientSubject()).isEqualTo("learner-1");
        assertThat(row.channel()).isEqualTo("IN_APP");
        assertThat(row.templateKey()).isEqualTo("course.published");
        assertThat(row.status()).isEqualTo(NotificationStatus.FAILED);
        assertThat(row.attempts()).isEqualTo(1);
        assertThat(row.createdAt()).isEqualTo(now);
        assertThat(row.retryable()).isFalse();
        verify(repository).findAll(any(Specification.class), any(Pageable.class));
    }

    @Test
    void marksOnlyTerminalFailedNotificationsAsRetryable() {
        var repository = mock(NotificationRepository.class);
        var now = Instant.parse("2026-12-25T10:00:00Z");
        var terminal = NotificationEntity.pending("learner-1", "EMAIL", "welcome", "{}", "terminal", now);
        terminal.markSending(now);
        terminal.markFailed("permanent", null);
        when(repository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(terminal), Pageable.ofSize(20), 1));

        var result = new AdminNotificationQueryService(repository)
                .search(0, 20, NotificationStatus.FAILED, null);

        assertThat(result.getContent().getFirst().retryable()).isTrue();
    }

    @Test
    void rejectsInvalidPageAndSizeWithoutQueryingRepository() {
        var repository = mock(NotificationRepository.class);
        var service = new AdminNotificationQueryService(repository);

        assertThatThrownBy(() -> service.search(-1, 20, null, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.search(0, 101, null, null))
                .isInstanceOf(IllegalArgumentException.class);

        verifyNoInteractions(repository);
    }
}
