package io.prouzal.notification.infrastructure.persistence;

import io.prouzal.notification.domain.model.NotificationStatus;
import io.prouzal.notification.infrastructure.persistence.entity.NotificationEntity;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class NotificationDeliveryLifecycleTest {
    @Test
    void pendingNotificationCanBeClaimedAndDeliveredThenRead() {
        Instant now = Instant.parse("2026-12-24T10:00:00Z");
        NotificationEntity notification = NotificationEntity.pending(
                "oidc-subject", "IN_APP", "assignment-created", "{\"title\":\"New assignment\"}",
                "assignment-123", now);

        notification.markSending(now.plusSeconds(1));
        assertEquals(NotificationStatus.SENDING, notification.getStatus());
        assertEquals(now.plusSeconds(1), notification.getClaimedAt());

        notification.markSent(now.plusSeconds(2));
        assertEquals(NotificationStatus.SENT, notification.getStatus());
        assertNull(notification.getClaimedAt());
        assertNull(notification.getNextAttemptAt());

        notification.markRead(now.plusSeconds(3));
        assertEquals(NotificationStatus.READ, notification.getStatus());
        assertEquals(now.plusSeconds(3), notification.getReadAt());
    }

    @Test
    void failedNotificationCanBeRetriedOrMadeTerminal() {
        Instant now = Instant.parse("2026-12-24T10:00:00Z");
        NotificationEntity notification = NotificationEntity.pending(
                "oidc-subject", "EMAIL", "assignment-created", "{\"subject\":\"A\",\"body\":\"B\"}",
                "assignment-456", now);

        notification.markSending(now.plusSeconds(1));
        notification.markFailed("SMTP unavailable", now.plusSeconds(30));
        assertEquals(NotificationStatus.FAILED, notification.getStatus());
        assertEquals(1, notification.getAttempts());
        assertEquals(now.plusSeconds(30), notification.getNextAttemptAt());
        assertNull(notification.getClaimedAt());

        notification.markSending(now.plusSeconds(31));
        notification.markFailed("SMTP unavailable", null);
        assertEquals(NotificationStatus.FAILED, notification.getStatus());
        assertEquals(2, notification.getAttempts());
        assertNull(notification.getNextAttemptAt());
    }

    @Test
    void manuallyRetriesOnlyTerminalFailuresAndPreservesAttemptHistory() {
        Instant now = Instant.parse("2026-12-24T10:00:00Z");
        NotificationEntity terminal = NotificationEntity.pending(
                "oidc-subject", "EMAIL", "assignment-created", "{}", "terminal-1", now);
        terminal.markSending(now.plusSeconds(1));
        terminal.markFailed("SMTP unavailable", null);

        terminal.retryManually();

        assertEquals(NotificationStatus.PENDING, terminal.getStatus());
        assertEquals(1, terminal.getAttempts());
        assertEquals("SMTP unavailable", terminal.getLastError());
        assertNull(terminal.getNextAttemptAt());
        terminal.markSending(now.plusSeconds(2));
        assertEquals(NotificationStatus.SENDING, terminal.getStatus());

        NotificationEntity scheduled = NotificationEntity.pending(
                "oidc-subject", "EMAIL", "assignment-created", "{}", "scheduled-1", now);
        scheduled.markSending(now.plusSeconds(1));
        scheduled.markFailed("temporary", now.plusSeconds(30));
        assertThrows(IllegalStateException.class, scheduled::retryManually);
    }

    @Test
    void readNotificationsCannotBeClaimedAgain() {
        Instant now = Instant.now();
        NotificationEntity notification = NotificationEntity.pending(
                "oidc-subject", "IN_APP", "notice", "{}", "notice-1", now);
        notification.markSending(now);
        notification.markSent(now);
        notification.markRead(now);

        assertThrows(IllegalStateException.class, () -> notification.markSending(now.plusSeconds(1)));
    }
}
