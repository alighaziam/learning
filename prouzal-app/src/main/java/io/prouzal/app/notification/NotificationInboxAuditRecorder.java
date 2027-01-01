package io.prouzal.app.notification;

import io.prouzal.kernel.audit.AuditService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Records notification inbox access without persisting notification payloads or recipient data. */
@Service
public class NotificationInboxAuditRecorder {
    private final AuditService audit;

    public NotificationInboxAuditRecorder(AuditService audit) {
        this.audit = audit;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(String actor, String action, String scope, long itemCount) {
        audit.record(actor, action, "NOTIFICATION_INBOX", scope, "SUCCESS", null,
                "items=" + itemCount);
    }
}
