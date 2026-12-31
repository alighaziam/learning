package io.prouzal.app.notification;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.prouzal.notification.application.NotificationClaimService;
import io.prouzal.notification.application.NotificationDeliveryTask;
import io.prouzal.users.application.UserProfileService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class NotificationDeliveryWorkerTest {
    private NotificationClaimService claims;
    private UserProfileService users;
    private ObjectProvider<JavaMailSender> senders;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        claims = mock(NotificationClaimService.class);
        users = mock(UserProfileService.class);
        senders = mock(ObjectProvider.class);
    }

    @Test
    void marksInAppNotificationDelivered() {
        var task = task("IN_APP", "{}", 0);
        when(claims.claimBatch(any(), eq(20))).thenReturn(List.of(task));
        var worker = worker("");

        worker.deliverBatch();

        verify(claims).markSent(eq("n-1"), eq("claim-1"), any(Instant.class));
        verify(claims, never()).markFailed(anyString(), anyString(), anyString(), any(), any());
        verifyNoInteractions(users, senders);
    }

    @Test
    void sendsEmailUsingActiveProfileAddressAndPayload() {
        JavaMailSender sender = mock(JavaMailSender.class);
        when(senders.getIfAvailable()).thenReturn(sender);
        when(users.findEmailBySubject("subject-1")).thenReturn(Optional.of("learner@example.test"));
        when(claims.claimBatch(any(), eq(20))).thenReturn(List.of(task("EMAIL",
                "{\"subject\":\"New assignment\",\"body\":\"A new assignment is available.\"}", 0)));
        var worker = worker("no-reply@example.test");

        worker.deliverBatch();

        var message = org.mockito.ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(sender).send(message.capture());
        assertEquals("learner@example.test", message.getValue().getTo()[0]);
        assertEquals("New assignment", message.getValue().getSubject());
        assertEquals("A new assignment is available.", message.getValue().getText());
        verify(claims).markSent(eq("n-1"), eq("claim-1"), any(Instant.class));
    }

    @Test
    void retriesWhenSmtpIsNotConfigured() {
        when(senders.getIfAvailable()).thenReturn(null);
        when(claims.claimBatch(any(), eq(20))).thenReturn(List.of(task("EMAIL",
                "{\"subject\":\"Notice\",\"body\":\"Hello\"}", 0)));

        worker("no-reply@example.test").deliverBatch();

        verify(claims).markFailed(eq("n-1"), eq("claim-1"), contains("SMTP"), any(Instant.class), any(Instant.class));
        verify(claims, never()).markSent(anyString(), anyString(), any());
    }

    @Test
    void stopsRetryingAfterConfiguredAttemptLimit() {
        when(claims.claimBatch(any(), eq(20))).thenReturn(List.of(task("SMS", "{}", 7)));

        worker("no-reply@example.test").deliverBatch();

        var retryAt = org.mockito.ArgumentCaptor.forClass(Instant.class);
        verify(claims).markFailed(eq("n-1"), eq("claim-1"), contains("SMS provider"), retryAt.capture(), any(Instant.class));
        assertNull(retryAt.getValue());
    }

    @Test
    void retriesWhenRecipientEmailIsUnavailable() {
        JavaMailSender sender = mock(JavaMailSender.class);
        when(senders.getIfAvailable()).thenReturn(sender);
        when(users.findEmailBySubject("subject-1")).thenReturn(Optional.empty());
        when(claims.claimBatch(any(), eq(20))).thenReturn(List.of(task("EMAIL",
                "{\"subject\":\"Notice\",\"body\":\"Hello\"}", 0)));

        worker("no-reply@example.test").deliverBatch();

        verify(sender, never()).send(any(SimpleMailMessage.class));
        verify(claims).markFailed(eq("n-1"), eq("claim-1"), contains("Recipient email"), any(Instant.class), any(Instant.class));
        verify(claims, never()).markSent(anyString(), anyString(), any());
    }

    @Test
    void retriesMalformedEmailPayloadWithoutSendingAnEmail() {
        JavaMailSender sender = mock(JavaMailSender.class);
        when(senders.getIfAvailable()).thenReturn(sender);
        when(users.findEmailBySubject("subject-1")).thenReturn(Optional.of("learner@example.test"));
        when(claims.claimBatch(any(), eq(20))).thenReturn(List.of(task("EMAIL", "{invalid-json", 0)));

        worker("no-reply@example.test").deliverBatch();

        verify(sender, never()).send(any(SimpleMailMessage.class));
        verify(claims).markFailed(eq("n-1"), eq("claim-1"), contains("Unexpected character"), any(Instant.class), any(Instant.class));
    }

    @Test
    void appliesExponentialRetryDelayToTransientDeliveryFailures() {
        when(claims.claimBatch(any(), eq(20))).thenReturn(List.of(task("PUSH", "{}", 1)));

        worker("no-reply@example.test").deliverBatch();

        var retryAt = org.mockito.ArgumentCaptor.forClass(Instant.class);
        var failedAt = org.mockito.ArgumentCaptor.forClass(Instant.class);
        verify(claims).markFailed(eq("n-1"), eq("claim-1"), contains("Push provider"), retryAt.capture(), failedAt.capture());
        long delaySeconds = retryAt.getValue().getEpochSecond() - failedAt.getValue().getEpochSecond();
        assertTrue(delaySeconds >= 59 && delaySeconds <= 60, "expected approximately 60 seconds of retry delay");
    }

    @Test
    void continuesProcessingTheBatchAfterOneDeliveryFails() {
        when(claims.claimBatch(any(), eq(20))).thenReturn(List.of(
                task("SMS", "{}", 0), new NotificationDeliveryTask("n-2", "claim-2", "subject-2", "IN_APP", "assignment-created", "{}", 0)));

        worker("no-reply@example.test").deliverBatch();

        verify(claims).markFailed(eq("n-1"), eq("claim-1"), contains("SMS provider"), any(Instant.class), any(Instant.class));
        verify(claims).markSent(eq("n-2"), eq("claim-2"), any(Instant.class));
    }

    private NotificationDeliveryWorker worker(String from) {
        return new NotificationDeliveryWorker(claims, users, senders, new ObjectMapper(), from, 8);
    }

    private NotificationDeliveryTask task(String channel, String payload, int attempts) {
        return new NotificationDeliveryTask("n-1", "claim-1", "subject-1", channel, "assignment-created", payload, attempts);
    }
}
