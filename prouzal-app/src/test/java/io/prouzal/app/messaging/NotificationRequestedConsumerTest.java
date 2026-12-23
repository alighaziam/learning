package io.prouzal.app.messaging;

import io.prouzal.app.messaging.inbox.ProcessedMessageEntity;
import io.prouzal.app.messaging.inbox.ProcessedMessageRepository;
import io.prouzal.notification.infrastructure.persistence.entity.NotificationEntity;
import io.prouzal.notification.infrastructure.persistence.repository.NotificationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class NotificationRequestedConsumerTest {
    private ProcessedMessageRepository processedMessages;
    private NotificationRepository notifications;
    private NotificationRequestedConsumer consumer;

    @BeforeEach
    void setUp() {
        processedMessages = mock(ProcessedMessageRepository.class);
        notifications = mock(NotificationRepository.class);
        consumer = new NotificationRequestedConsumer(new com.fasterxml.jackson.databind.ObjectMapper(),
                processedMessages, notifications);
    }

    @Test
    void duplicateEventIsIgnoredWithoutLoadingNotification() {
        String eventId = UUID.randomUUID().toString();
        when(processedMessages.existsById(eventId)).thenReturn(true);

        assertDoesNotThrow(() -> consumer.consume(message(eventId, "notification.requested", "{}")));

        verify(processedMessages).existsById(eventId);
        verifyNoInteractions(notifications);
        verify(processedMessages, never()).save(any(ProcessedMessageEntity.class));
    }

    @Test
    void validEventIsRecordedInInboxButDoesNotMarkNotificationAsSent() {
        String eventId = UUID.randomUUID().toString();
        String notificationId = UUID.randomUUID().toString();
        NotificationEntity notification = NotificationEntity.pending(
                "user-123", "EMAIL", "welcome", "welcome-message", "welcome-1", Instant.now());
        when(processedMessages.existsById(eventId)).thenReturn(false);
        when(notifications.findById(notificationId)).thenReturn(Optional.of(notification));

        String body = """
                {"notificationId":"%s","recipientSubject":"user-123","channel":"EMAIL",
                 "templateKey":"welcome","payload":"welcome-message"}
                """.formatted(notificationId);

        assertDoesNotThrow(() -> consumer.consume(message(eventId, "notification.requested", body)));

        verify(processedMessages).save(argThat(saved ->
                saved.getEventId().equals(eventId)
                        && saved.getEventType().equals("notification.requested")));
        assertEquals("PENDING", notification.getStatus().name());
    }

    @Test
    void rejectsInvalidHeadersAndMalformedPayloadWithoutRequeue() {
        assertThrows(AmqpRejectAndDontRequeueException.class,
                () -> consumer.consume(message("", "notification.requested", "{}")));
        assertThrows(AmqpRejectAndDontRequeueException.class,
                () -> consumer.consume(message(UUID.randomUUID().toString(), "wrong.type", "{}")));
        assertThrows(AmqpRejectAndDontRequeueException.class,
                () -> consumer.consume(message(UUID.randomUUID().toString(), "notification.requested", "{")));
        verifyNoInteractions(notifications);
        verify(processedMessages, never()).save(any(ProcessedMessageEntity.class));
    }

    @Test
    void mismatchedPersistedNotificationIsRejected() {
        String eventId = UUID.randomUUID().toString();
        String notificationId = UUID.randomUUID().toString();
        NotificationEntity notification = NotificationEntity.pending(
                "user-123", "EMAIL", "welcome", "welcome-message", "welcome-2", Instant.now());
        when(processedMessages.existsById(eventId)).thenReturn(false);
        when(notifications.findById(notificationId)).thenReturn(Optional.of(notification));

        String body = """
                {"notificationId":"%s","recipientSubject":"someone-else","channel":"EMAIL",
                 "templateKey":"welcome","payload":"welcome-message"}
                """.formatted(notificationId);

        assertThrows(AmqpRejectAndDontRequeueException.class,
                () -> consumer.consume(message(eventId, "notification.requested", body)));
        verify(processedMessages, never()).save(any(ProcessedMessageEntity.class));
    }

    @Test
    void missingNotificationRemainsRetryable() {
        String eventId = UUID.randomUUID().toString();
        String notificationId = UUID.randomUUID().toString();
        when(processedMessages.existsById(eventId)).thenReturn(false);
        when(notifications.findById(notificationId)).thenReturn(Optional.empty());

        String body = """
                {"notificationId":"%s","recipientSubject":"user-123","channel":"EMAIL",
                 "templateKey":"welcome","payload":"welcome-message"}
                """.formatted(notificationId);

        assertThrows(AmqpRejectAndDontRequeueException.class,
                () -> consumer.consume(message(eventId, "notification.requested", body)));
        verify(processedMessages, never()).save(any(ProcessedMessageEntity.class));
    }

    private Message message(String id, String eventType, String body) {
        MessageProperties properties = new MessageProperties();
        properties.setMessageId(id);
        properties.setHeader("eventType", eventType);
        return new Message(body.getBytes(StandardCharsets.UTF_8), properties);
    }
}
