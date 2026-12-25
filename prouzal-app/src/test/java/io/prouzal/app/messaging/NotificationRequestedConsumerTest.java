package io.prouzal.app.messaging;

import io.prouzal.app.messaging.inbox.ProcessedMessageEntity;
import io.prouzal.app.messaging.inbox.ProcessedMessageRepository;
import io.prouzal.notification.application.NotificationCommandService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;

import java.nio.charset.StandardCharsets;
import java.util.NoSuchElementException;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class NotificationRequestedConsumerTest {
    private ProcessedMessageRepository processedMessages;
    private NotificationCommandService notifications;
    private NotificationRequestedConsumer consumer;

    @BeforeEach
    void setUp() {
        processedMessages = mock(ProcessedMessageRepository.class);
        notifications = mock(NotificationCommandService.class);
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
    void validEventIsRecordedOnlyAfterModuleConfirmsPersistedNotification() {
        String eventId = UUID.randomUUID().toString();
        String notificationId = UUID.randomUUID().toString();
        when(processedMessages.existsById(eventId)).thenReturn(false);
        when(notifications.matchesPersistedNotification(
                notificationId, "user-123", "EMAIL", "welcome", "welcome-message")).thenReturn(true);

        String body = """
                {"notificationId":"%s","recipientSubject":"user-123","channel":"EMAIL",
                 "templateKey":"welcome","payload":"welcome-message"}
                """.formatted(notificationId);

        assertDoesNotThrow(() -> consumer.consume(message(eventId, "notification.requested", body)));

        verify(notifications).matchesPersistedNotification(
                notificationId, "user-123", "EMAIL", "welcome", "welcome-message");
        verify(processedMessages).save(argThat(saved ->
                saved.getEventId().equals(eventId)
                        && saved.getEventType().equals("notification.requested")));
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
    void rejectsNotificationThatDoesNotMatchItsPersistedRecord() {
        String eventId = UUID.randomUUID().toString();
        String notificationId = UUID.randomUUID().toString();
        when(processedMessages.existsById(eventId)).thenReturn(false);
        when(notifications.matchesPersistedNotification(anyString(), anyString(), anyString(), anyString(), anyString()))
                .thenReturn(false);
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
        when(notifications.matchesPersistedNotification(anyString(), anyString(), anyString(), anyString(), anyString()))
                .thenThrow(new NoSuchElementException());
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
