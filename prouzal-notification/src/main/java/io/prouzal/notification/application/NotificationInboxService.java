package io.prouzal.notification.application;

import io.prouzal.notification.domain.model.NotificationStatus;
import io.prouzal.notification.infrastructure.persistence.entity.NotificationEntity;
import io.prouzal.notification.infrastructure.persistence.repository.NotificationRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

@Service
public class NotificationInboxService {
    private final NotificationRepository notifications;
    private final Clock clock;

    public NotificationInboxService(NotificationRepository notifications) {
        this(notifications, Clock.systemUTC());
    }

    NotificationInboxService(NotificationRepository notifications, Clock clock) {
        this.notifications = notifications;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public NotificationPage list(String recipientSubject, int page, int size, boolean unreadOnly) {
        requireSubject(recipientSubject);
        if (page < 0 || size < 1 || size > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid page or size");
        }
        var pageable = PageRequest.of(page, size,
                Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id")));
        var result = unreadOnly
                ? notifications.findByRecipientSubjectAndStatusOrderByCreatedAtDesc(
                        recipientSubject, NotificationStatus.SENT, pageable)
                : notifications.findByRecipientSubjectOrderByCreatedAtDesc(recipientSubject, pageable);
        long unread = notifications.countByRecipientSubjectAndStatus(recipientSubject, NotificationStatus.SENT);
        return new NotificationPage(result.getContent().stream().map(this::item).toList(),
                page, size, result.getTotalElements(), result.getTotalPages(), unread);
    }

    @Transactional
    public NotificationItem markRead(String id, String recipientSubject) {
        requireSubject(recipientSubject);
        var notification = notifications.findByIdAndRecipientSubject(id, recipientSubject)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (notification.getStatus() != NotificationStatus.SENT
                && notification.getStatus() != NotificationStatus.READ) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Notification is not available to read");
        }
        notification.markRead(clock.instant());
        return item(notification);
    }

    @Transactional
    public int markAllRead(String recipientSubject) {
        requireSubject(recipientSubject);
        return notifications.markAllRead(recipientSubject, clock.instant());
    }

    private static void requireSubject(String subject) {
        if (subject == null || subject.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
    }

    private NotificationItem item(NotificationEntity notification) {
        return new NotificationItem(notification.getId(), notification.getChannel(), notification.getTemplateKey(),
                notification.getPayload(), notification.getStatus().name(), notification.getCreatedAt(),
                notification.getSentAt(), notification.getReadAt());
    }

    public record NotificationItem(String id, String channel, String templateKey, String payload,
                                   String status, Instant createdAt, Instant sentAt, Instant readAt) {}
    public record NotificationPage(List<NotificationItem> items, int page, int size,
                                   long totalElements, int totalPages, long unreadCount) {}
}
