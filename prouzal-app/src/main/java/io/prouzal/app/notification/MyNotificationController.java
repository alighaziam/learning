package io.prouzal.app.notification;

import io.prouzal.notification.application.NotificationInboxService;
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

    public MyNotificationController(NotificationInboxService notifications) {
        this.notifications = notifications;
    }

    @GetMapping
    public NotificationInboxService.NotificationPage list(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(defaultValue = "false") boolean unreadOnly,
            JwtAuthenticationToken authentication) {
        try {
            return notifications.list(subject(authentication), page, size, unreadOnly);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        }
    }

    @PatchMapping("/{id}/read")
    public NotificationInboxService.NotificationItem markRead(
            @PathVariable String id, JwtAuthenticationToken authentication) {
        try {
            return notifications.markRead(id, subject(authentication));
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
            return notifications.markAllRead(subject(authentication));
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, ex.getMessage(), ex);
        }
    }

    private String subject(JwtAuthenticationToken authentication) {
        String subject = authentication == null ? null : authentication.getToken().getSubject();
        if (subject == null || subject.isBlank()) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        return subject;
    }
}
