package io.prouzal.app.notification;

import io.prouzal.notification.infrastructure.persistence.repository.NotificationRepository;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/v1/me/notifications")
@PreAuthorize("isAuthenticated()")
public class MyNotificationController {
    private final NotificationRepository notifications;

    public MyNotificationController(NotificationRepository notifications) {
        this.notifications = notifications;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public NotificationPage list(@RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(defaultValue = "false") boolean unreadOnly,
            JwtAuthenticationToken authentication) {
        if (page < 0 || size < 1 || size > 100) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid page or size");
        String subject = subject(authentication);
        var pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by("id")));
        var result = unreadOnly
                ? notifications.findByRecipientSubjectAndStatusOrderByCreatedAtDesc(subject,
                        io.prouzal.notification.domain.model.NotificationStatus.SENT, pageable)
                : notifications.findByRecipientSubjectOrderByCreatedAtDesc(subject, pageable);
        long unread = notifications.countByRecipientSubjectAndStatus(subject,
                io.prouzal.notification.domain.model.NotificationStatus.SENT);
        return new NotificationPage(result.getContent().stream().map(n -> new NotificationItem(
                n.getId(), n.getChannel(), n.getTemplateKey(), n.getPayload(), n.getStatus().name(),
                n.getCreatedAt(), n.getSentAt(), n.getReadAt())).toList(),
                page, size, result.getTotalElements(), result.getTotalPages(), unread);
    }

    @PatchMapping("/{id}/read")
    @Transactional
    public NotificationItem markRead(@PathVariable String id, JwtAuthenticationToken authentication) {
        var notification = notifications.findByIdAndRecipientSubject(id, subject(authentication))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (notification.getStatus() == io.prouzal.notification.domain.model.NotificationStatus.SENT
                || notification.getStatus() == io.prouzal.notification.domain.model.NotificationStatus.READ) {
            notification.markRead(Instant.now());
        } else {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Notification is not available to read");
        }
        return new NotificationItem(notification.getId(), notification.getChannel(), notification.getTemplateKey(),
                notification.getPayload(), notification.getStatus().name(), notification.getCreatedAt(),
                notification.getSentAt(), notification.getReadAt());
    }

    @PatchMapping("/read-all")
    @Transactional
    public int markAllRead(JwtAuthenticationToken authentication) {
        return notifications.markAllRead(subject(authentication), Instant.now());
    }

    private String subject(JwtAuthenticationToken authentication) {
        String subject = authentication == null ? null : authentication.getToken().getSubject();
        if (subject == null || subject.isBlank()) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        return subject;
    }

    public record NotificationItem(String id, String channel, String templateKey, String payload,
            String status, Instant createdAt, Instant sentAt, Instant readAt) {}
    public record NotificationPage(List<NotificationItem> items, int page, int size,
            long totalElements, int totalPages, long unreadCount) {}
}
