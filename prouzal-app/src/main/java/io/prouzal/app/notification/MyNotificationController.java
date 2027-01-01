package io.prouzal.app.notification;

import io.prouzal.notification.application.NotificationInboxService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.NoSuchElementException;

@RestController
@Validated
@RequestMapping("/api/v1/me/notifications")
@PreAuthorize("isAuthenticated()")
public class MyNotificationController {
    private final NotificationInboxService notifications;
    private final NotificationInboxAuditRecorder auditRecorder;
    private static final Logger log = LoggerFactory.getLogger(MyNotificationController.class);

    public MyNotificationController(NotificationInboxService notifications) {
        this(notifications, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public MyNotificationController(NotificationInboxService notifications, NotificationInboxAuditRecorder auditRecorder) {
        this.notifications = notifications;
        this.auditRecorder = auditRecorder;
    }

    @GetMapping
    public NotificationInboxService.NotificationPage list(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(defaultValue = "false") boolean unreadOnly,
            JwtAuthenticationToken authentication) {
        try {
            String actor = subject(authentication);
            NotificationInboxService.NotificationPage result = notifications.list(actor, page, size, unreadOnly);
            recordRead(actor, "NOTIFICATION_INBOX_VIEWED", "inbox-list", result.totalElements());
            return result;
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        }
    }

    @PatchMapping("/{id}/read")
    public NotificationInboxService.NotificationItem markRead(
            @PathVariable String id, JwtAuthenticationToken authentication) {
        try {
            String actor = subject(authentication);
            NotificationInboxService.NotificationItem result = notifications.markRead(id, actor);
            recordRead(actor, "NOTIFICATION_MARKED_READ", id, 1);
            return result;
        } catch (NoSuchElementException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, ex.getMessage(), ex);
        } catch (IllegalStateException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, ex.getMessage(), ex);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, ex.getMessage(), ex);
        }
    }

    @PatchMapping("/read-all")
    public int markAllRead(JwtAuthenticationToken authentication) {
        try {
            String actor = subject(authentication);
            int updated = notifications.markAllRead(actor);
            recordRead(actor, "NOTIFICATIONS_MARKED_ALL_READ", "inbox-all", updated);
            return updated;
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, ex.getMessage(), ex);
        }
    }

    private void recordRead(String actor, String action, String scope, long itemCount) {
        if (auditRecorder == null) return;
        try {
            auditRecorder.record(actor, action, scope, itemCount);
        } catch (RuntimeException exception) {
            // Notification operations have already completed; audit failure must not change their outcome.
            log.error("Unable to persist notification inbox audit event", exception);
        }
    }

    private String subject(JwtAuthenticationToken authentication) {
        String subject = authentication == null ? null : authentication.getToken().getSubject();
        if (subject == null || subject.isBlank()) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        return subject;
    }
}
