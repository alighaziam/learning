package io.prouzal.app.notification;

import io.prouzal.notification.infrastructure.persistence.repository.NotificationRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
public class NotificationClaimService {
    private final NotificationRepository notifications;

    public NotificationClaimService(NotificationRepository notifications) {
        this.notifications = notifications;
    }

    @Transactional
    public java.util.List<NotificationDeliveryTask> claimBatch(Instant now, int limit) {
        notifications.recoverStaleClaims(now.minusSeconds(300), now);
        var due = notifications.lockDue(now, java.util.List.of(io.prouzal.notification.domain.model.NotificationStatus.PENDING, io.prouzal.notification.domain.model.NotificationStatus.FAILED), PageRequest.of(0, Math.min(Math.max(limit, 1), 50)));
        return due.stream().map(notification -> {
            notification.markSending(now);
            return new NotificationDeliveryTask(notification.getId(), notification.getRecipientSubject(),
                    notification.getChannel(), notification.getTemplateKey(), notification.getPayload(),
                    notification.getAttempts());
        }).toList();
    }

    @Transactional
    public void markSent(String id, Instant now) {
        notifications.findById(id).ifPresent(notification -> notification.markSent(now));
    }

    @Transactional
    public void markFailed(String id, String reason, Instant retryAt, Instant now) {
        notifications.findById(id).ifPresent(notification -> notification.markFailed(reason, retryAt, now));
    }
}
