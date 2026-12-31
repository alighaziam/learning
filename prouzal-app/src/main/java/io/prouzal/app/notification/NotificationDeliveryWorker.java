package io.prouzal.app.notification;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.prouzal.users.application.UserProfileService;
import io.prouzal.notification.application.NotificationClaimService;
import io.prouzal.notification.application.NotificationDeliveryTask;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Locale;

@Component
public class NotificationDeliveryWorker {
    private final NotificationClaimService claims;
    private final UserProfileService users;
    private final ObjectProvider<JavaMailSender> mailSenders;
    private final ObjectMapper mapper;
    private final String fromAddress;
    private final int maxAttempts;

    public NotificationDeliveryWorker(NotificationClaimService claims, UserProfileService users,
            ObjectProvider<JavaMailSender> mailSenders, ObjectMapper mapper,
            @Value("${prouzal.notification.email-from:}") String fromAddress,
            @Value("${prouzal.notification.max-attempts:8}") int maxAttempts) {
        this.claims = claims;
        this.users = users;
        this.mailSenders = mailSenders;
        this.mapper = mapper;
        this.fromAddress = fromAddress;
        this.maxAttempts = Math.max(1, maxAttempts);
    }

    @Scheduled(fixedDelayString = "${prouzal.notification.delivery-poll-ms:5000}")
    public void deliverBatch() {
        var tasks = claims.claimBatch(Instant.now(), 20);
        for (var task : tasks) {
            try {
                deliver(task);
                claims.markSent(task.id(), task.claimToken(), Instant.now());
            } catch (Exception exception) {
                int nextAttempt = task.attempts() + 1;
                long delay = Math.min(21600L, 30L * (1L << Math.min(nextAttempt - 1, 10)));
                String reason = exception.getMessage() == null
                        ? exception.getClass().getSimpleName() : exception.getMessage();
                claims.markFailed(task.id(), task.claimToken(), reason, nextAttempt >= maxAttempts ? null
                        : Instant.now().plusSeconds(delay), Instant.now());
            }
        }
    }

    private void deliver(NotificationDeliveryTask task) throws Exception {
        switch (task.channel().toUpperCase(Locale.ROOT)) {
            case "IN_APP" -> { /* Persisted notification is the recipient's inbox item. */ }
            case "EMAIL" -> sendEmail(task);
            case "SMS" -> throw new IllegalStateException("SMS provider is not configured");
            case "PUSH" -> throw new IllegalStateException("Push provider is not configured");
            default -> throw new IllegalArgumentException("Unsupported notification channel");
        }
    }

    private void sendEmail(NotificationDeliveryTask task) throws Exception {
        JavaMailSender sender = mailSenders.getIfAvailable();
        if (sender == null || fromAddress.isBlank()) {
            throw new IllegalStateException("SMTP delivery is not configured");
        }
        String recipient = users.findEmailBySubject(task.recipientSubject())
                .orElseThrow(() -> new IllegalStateException("Recipient email is unavailable"));
        JsonNode payload = mapper.readTree(task.payload());
        String subject = requiredText(payload, "subject");
        String body = requiredText(payload, "body");
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(fromAddress);
        message.setTo(recipient);
        message.setSubject(subject);
        message.setText(body);
        sender.send(message);
    }

    private String requiredText(JsonNode payload, String field) {
        JsonNode value = payload.get(field);
        if (value == null || !value.isTextual() || value.asText().isBlank()) {
            throw new IllegalArgumentException("Email notification payload requires a non-empty " + field);
        }
        return value.asText();
    }
}
