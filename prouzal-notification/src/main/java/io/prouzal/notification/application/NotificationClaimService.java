package io.prouzal.notification.application;

import io.prouzal.notification.infrastructure.persistence.repository.NotificationRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
public class NotificationClaimService {
    private final NotificationRepository notifications;

    public NotificationClaimService(NotificationRepository notifications) {
        this.notifications = notifications;
    }

    @Transactional
    public List<NotificationDeliveryTask> claimBatch(Instant now, int limit) {
        notifications.recoverStaleClaims(now.minusSeconds(300), now);
        var due = notifications.lockDue(now, PageRequest.of(0, Math.min(Math.max(limit, 1), 50)));
        return due.stream().map(notification -> {
            String claimToken = notification.markSending(now);
            return new NotificationDeliveryTask(notification.getId(), claimToken, notification.getRecipientSubject(),
                    notification.getChannel(), notification.getTemplateKey(), notification.getPayload(),
                    notification.getAttempts());
        }).toList();
    }

    @Transactional
    public boolean markSent(String id, String claimToken, Instant now) {
        return notifications.completeClaim(id, claimToken, now) == 1;
    }

    @Transactional
    public boolean markFailed(String id, String claimToken, String reason, Instant retryAt, Instant now) {
        String safeReason = reason == null ? "Delivery failed" : reason.substring(0, Math.min(reason.length(), 1000));
        return notifications.failClaim(id, claimToken, safeReason, retryAt) == 1;
    }
}
