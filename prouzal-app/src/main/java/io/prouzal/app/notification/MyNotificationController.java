package io.prouzal.app.notification;

import io.prouzal.notification.application.NotificationInboxService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.*;

@RestController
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
        return notifications.list(subject(authentication), page, size, unreadOnly);
    }

    @PatchMapping("/{id}/read")
    public NotificationInboxService.NotificationItem markRead(
            @PathVariable String id, JwtAuthenticationToken authentication) {
        return notifications.markRead(id, subject(authentication));
    }

    @PatchMapping("/read-all")
    public int markAllRead(JwtAuthenticationToken authentication) {
        return notifications.markAllRead(subject(authentication));
    }

    private String subject(JwtAuthenticationToken authentication) {
        return authentication == null ? null : authentication.getToken().getSubject();
    }
}
