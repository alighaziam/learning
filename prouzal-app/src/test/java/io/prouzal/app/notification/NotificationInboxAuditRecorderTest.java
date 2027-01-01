package io.prouzal.app.notification;

import io.prouzal.kernel.audit.AuditService;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class NotificationInboxAuditRecorderTest {
    @Test
    void recordsInboxAccessWithoutNotificationPayloadOrRecipientDetails() {
        AuditService audit = mock(AuditService.class);
        NotificationInboxAuditRecorder recorder = new NotificationInboxAuditRecorder(audit);

        recorder.record("user-subject", "NOTIFICATION_INBOX_VIEWED", "inbox-list", 12);

        verify(audit).record("user-subject", "NOTIFICATION_INBOX_VIEWED", "NOTIFICATION_INBOX",
                "inbox-list", "SUCCESS", null, "items=12");
    }
}
