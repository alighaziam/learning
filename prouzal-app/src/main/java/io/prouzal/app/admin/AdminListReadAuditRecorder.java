package io.prouzal.app.admin;

import io.prouzal.kernel.audit.AuditService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Records administrative list access without copying filters or row contents into audit details. */
@Service
public class AdminListReadAuditRecorder {
    private final AuditService audit;

    public AdminListReadAuditRecorder(AuditService audit) {
        this.audit = audit;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(String actor, String action, String scope, int page, int size, long totalElements) {
        audit.record(actor, action, scope, "COLLECTION", "SUCCESS", null,
                "page=" + page + ";size=" + size + ";total=" + totalElements);
    }
}
