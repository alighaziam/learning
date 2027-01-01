package io.prouzal.app.notification;

import io.prouzal.notification.application.NotificationInboxService;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.NoSuchElementException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MyNotificationControllerTest {

    private static final String SUBJECT = "learner-123";

    private final NotificationInboxService notifications = mock(NotificationInboxService.class);
    private final MyNotificationController controller = new MyNotificationController(notifications);

    @Test
    void listsAuthenticatedLearnersNotificationsWithRequestedFilters() {
        var expected = new NotificationInboxService.NotificationPage(List.of(), 1, 10, 0, 0, 0);
        when(notifications.list(SUBJECT, 1, 10, true)).thenReturn(expected);

        var result = controller.list(1, 10, true, authentication(SUBJECT));

        assertSame(expected, result);
        verify(notifications).list(SUBJECT, 1, 10, true);
    }

    @Test
    void mapsInvalidInboxPaginationToBadRequest() {
        when(notifications.list(SUBJECT, -1, 10, false))
                .thenThrow(new IllegalArgumentException("Invalid page or size"));

        var error = assertThrows(ResponseStatusException.class,
                () -> controller.list(-1, 10, false, authentication(SUBJECT)));

        assertEquals(400, error.getStatusCode().value());
        verify(notifications).list(SUBJECT, -1, 10, false);
    }

    @Test
    void rejectsMissingIdentityWithoutCallingInboxService() {
        var error = assertThrows(ResponseStatusException.class,
                () -> controller.list(0, 20, false, null));

        assertEquals(401, error.getStatusCode().value());
        verifyNoInteractions(notifications);
    }

    @Test
    void marksOwnedNotificationAsRead() {
        var expected = new NotificationInboxService.NotificationItem(
                "notification-1", "IN_APP", "assignment-created", "{}", "READ",
                Instant.parse("2026-12-25T10:00:00Z"), Instant.parse("2026-12-25T10:00:01Z"),
                Instant.parse("2026-12-25T10:00:02Z"));
        when(notifications.markRead("notification-1", SUBJECT)).thenReturn(expected);

        var result = controller.markRead("notification-1", authentication(SUBJECT));

        assertSame(expected, result);
        verify(notifications).markRead("notification-1", SUBJECT);
    }

    @Test
    void mapsMissingAndUnavailableNotificationsToNotFoundAndConflict() {
        when(notifications.markRead("missing", SUBJECT)).thenThrow(new NoSuchElementException());
        when(notifications.markRead("pending", SUBJECT))
                .thenThrow(new IllegalStateException("Notification is not available to read"));

        var missing = assertThrows(ResponseStatusException.class,
                () -> controller.markRead("missing", authentication(SUBJECT)));
        var unavailable = assertThrows(ResponseStatusException.class,
                () -> controller.markRead("pending", authentication(SUBJECT)));

        assertEquals(404, missing.getStatusCode().value());
        assertEquals(409, unavailable.getStatusCode().value());
    }

    @Test
    void marksAllOwnedNotificationsReadAndRejectsMissingIdentity() {
        when(notifications.markAllRead(SUBJECT)).thenReturn(3);

        assertEquals(3, controller.markAllRead(authentication(SUBJECT)));
        verify(notifications).markAllRead(SUBJECT);

        var error = assertThrows(ResponseStatusException.class,
                () -> controller.markAllRead(null));
        assertEquals(401, error.getStatusCode().value());
    }

    @Test
    void auditsSuccessfulInboxReadsWithoutRecordingNotificationPayload() {
        NotificationInboxAuditRecorder recorder = mock(NotificationInboxAuditRecorder.class);
        MyNotificationController audited = new MyNotificationController(notifications, recorder);
        var page = new NotificationInboxService.NotificationPage(List.of(), 0, 20, 4, 1, 2);
        when(notifications.list(SUBJECT, 0, 20, false)).thenReturn(page);

        assertSame(page, audited.list(0, 20, false, authentication(SUBJECT)));

        verify(recorder).record(SUBJECT, "NOTIFICATION_INBOX_VIEWED", "inbox-list", 4);
    }

    @Test
    void auditsSuccessfulMarkReadAndMarkAllReadActions() {
        NotificationInboxAuditRecorder recorder = mock(NotificationInboxAuditRecorder.class);
        MyNotificationController audited = new MyNotificationController(notifications, recorder);
        var item = new NotificationInboxService.NotificationItem("notification-9", "IN_APP",
                "reminder", "{\"private\":true}", "READ", Instant.now(), Instant.now(), Instant.now());
        when(notifications.markRead("notification-9", SUBJECT)).thenReturn(item);
        when(notifications.markAllRead(SUBJECT)).thenReturn(3);

        assertSame(item, audited.markRead("notification-9", authentication(SUBJECT)));
        assertEquals(3, audited.markAllRead(authentication(SUBJECT)));

        verify(recorder).record(SUBJECT, "NOTIFICATION_MARKED_READ", "notification-9", 1);
        verify(recorder).record(SUBJECT, "NOTIFICATIONS_MARKED_ALL_READ", "inbox-all", 3);
    }

    private JwtAuthenticationToken authentication(String subject) {
        Jwt jwt = Jwt.withTokenValue("test-token").header("alg", "none").subject(subject).build();
        return new JwtAuthenticationToken(jwt);
    }
}
