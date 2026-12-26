package io.prouzal.notification.application;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.prouzal.kernel.outbox.OutboxService;
import io.prouzal.notification.infrastructure.persistence.entity.NotificationEntity;
import io.prouzal.notification.infrastructure.persistence.repository.NotificationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;

@Service
public class NotificationCommandService {
    private final NotificationRepository notifications;
    private final OutboxService outbox;
    private final ObjectMapper mapper;

    public NotificationCommandService(NotificationRepository notifications, OutboxService outbox,
                                      ObjectMapper mapper) {
        this.notifications = notifications;
        this.outbox = outbox;
        this.mapper = mapper;
    }

    @Transactional
    public String requestInApp(String recipientSubject, String templateKey, String title,
                               String body, String idempotencyKey) {
        try {
            return request(recipientSubject, "IN_APP", templateKey,
                    mapper.writeValueAsString(Map.of("title", title, "body", body)), idempotencyKey);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Unable to serialize in-app notification", ex);
        }
    }

    @Transactional
    public String request(String recipientSubject, String channel, String templateKey,
                          String payload, String idempotencyKey) {
        var existing = notifications.findByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) return existing.get().getId();

        NotificationEntity notification = notifications.save(NotificationEntity.pending(
                recipientSubject, channel, templateKey, payload, idempotencyKey, Instant.now()));
        try {
            String event = mapper.writeValueAsString(Map.of(
                    "notificationId", notification.getId(),
                    "recipientSubject", recipientSubject,
                    "channel", channel,
                    "templateKey", templateKey,
                    "payload", payload));
            outbox.append("NOTIFICATION", notification.getId(), "notification.requested", event);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Unable to serialize notification event", ex);
        }
        return notification.getId();
    }

    @Transactional
    public void retryTerminalFailure(String id) {
        NotificationEntity notification = notifications.findById(id)
                .orElseThrow(NoSuchElementException::new);
        notification.retryManually();
        notifications.save(notification);
    }

    @Transactional(readOnly = true)
    public boolean matchesPersistedNotification(String id, String recipientSubject,
                                                String channel, String templateKey, String payload) {
        var notification = notifications.findById(id).orElseThrow(NoSuchElementException::new);
        return Objects.equals(notification.getRecipientSubject(), recipientSubject)
                && Objects.equals(notification.getChannel(), channel)
                && Objects.equals(notification.getTemplateKey(), templateKey)
                && Objects.equals(notification.getPayload(), payload);
    }
}
