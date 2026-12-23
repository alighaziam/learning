package io.prouzal.app.messaging;

import java.io.IOException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.prouzal.app.messaging.inbox.ProcessedMessageEntity;
import io.prouzal.app.messaging.inbox.ProcessedMessageRepository;
import io.prouzal.notification.infrastructure.persistence.repository.NotificationRepository;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Component
public class NotificationRequestedConsumer {
    private final ObjectMapper mapper;
    private final ProcessedMessageRepository processedMessages;
    private final NotificationRepository notifications;

    public NotificationRequestedConsumer(
            ObjectMapper mapper,
            ProcessedMessageRepository processedMessages,
            NotificationRepository notifications) {
        this.mapper = mapper;
        this.processedMessages = processedMessages;
        this.notifications = notifications;
    }

    @RabbitListener(queues = "${prouzal.messaging.notification-queue:prouzal.notification.requested}")
    @Transactional
    public void consume(Message message) {
        String eventId = message.getMessageProperties().getMessageId();
        Object eventTypeHeader = message.getMessageProperties().getHeaders().get("eventType");
        if (eventId == null || eventId.isBlank() || !"notification.requested".equals(eventTypeHeader)) {
            throw new AmqpRejectAndDontRequeueException("Invalid notification event headers");
        }

        if (processedMessages.existsById(eventId)) {
            return;
        }

        final JsonNode event;
        try {
            event = mapper.readTree(message.getBody());
        } catch (IOException ex) {
            throw new AmqpRejectAndDontRequeueException("Malformed notification event payload", ex);
        }

        String notificationId = text(event, "notificationId");
        String recipient = text(event, "recipientSubject");
        String channel = text(event, "channel");
        String template = text(event, "templateKey");
        String payload = text(event, "payload");

        var notification = notifications.findById(notificationId)
                .orElseThrow(() -> new AmqpRejectAndDontRequeueException(
                        "Notification row is missing for event " + eventId));

        if (!notification.getRecipientSubject().equals(recipient)
                || !notification.getChannel().equals(channel)
                || !notification.getTemplateKey().equals(template)
                || !notification.getPayload().equals(payload)) {
            throw new AmqpRejectAndDontRequeueException(
                    "Notification event does not match its persisted notification");
        }

        processedMessages.save(ProcessedMessageEntity.received(eventId, "notification.requested", Instant.now()));
    }

    private String text(JsonNode event, String field) {
        JsonNode value = event.get(field);
        if (value == null || !value.isTextual() || value.asText().isBlank()) {
            throw new AmqpRejectAndDontRequeueException("Missing or invalid event field: " + field);
        }
        return value.asText();
    }
}
