package io.prouzal.notification.application;

import io.prouzal.notification.domain.model.NotificationStatus;
import io.prouzal.notification.infrastructure.persistence.entity.NotificationEntity;
import io.prouzal.notification.infrastructure.persistence.repository.NotificationRepository;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Locale;

@Service
@Transactional(readOnly = true)
public class AdminNotificationQueryService {
    private final NotificationRepository notifications;

    public AdminNotificationQueryService(NotificationRepository notifications) {
        this.notifications = notifications;
    }

    public Page<NotificationRow> search(int page, int size, NotificationStatus status, String query) {
        validatePage(page, size);
        return notifications.findAll(filters(status, query),
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by("id"))))
                .map(value -> new NotificationRow(value.getId(), value.getRecipientSubject(), value.getChannel(),
                        value.getTemplateKey(), value.getStatus(), value.getAttempts(), value.getCreatedAt(),
                        value.getStatus() == NotificationStatus.FAILED && value.getNextAttemptAt() == null));
    }

    private static Specification<NotificationEntity> filters(NotificationStatus status, String query) {
        return (root, criteria, builder) -> {
            var predicates = new ArrayList<Predicate>();
            if (status != null) predicates.add(builder.equal(root.get("status"), status));
            if (query != null && !query.isBlank()) {
                String term = escapedLike(query);
                predicates.add(builder.or(
                        builder.like(builder.lower(root.get("recipientSubject")), term, '\\'),
                        builder.like(builder.lower(root.get("templateKey")), term, '\\'),
                        builder.like(builder.lower(root.get("channel")), term, '\\')));
            }
            return builder.and(predicates.toArray(Predicate[]::new));
        };
    }

    private static String escapedLike(String query) {
        return "%" + query.trim().toLowerCase(Locale.ROOT).replace("\\", "\\\\")
                .replace("%", "\\%").replace("_", "\\_") + "%";
    }

    private static void validatePage(int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new IllegalArgumentException("page must be >= 0 and size between 1 and 100");
        }
    }

    public record NotificationRow(String id, String recipientSubject, String channel, String templateKey,
                                  NotificationStatus status, int attempts, Instant createdAt, boolean retryable) {}
}
