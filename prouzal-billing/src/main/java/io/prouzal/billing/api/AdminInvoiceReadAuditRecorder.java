package io.prouzal.billing.api;

import io.prouzal.kernel.audit.AuditService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Records administrative invoice searches without copying sensitive billing filters or amounts. */
@Service
public class AdminInvoiceReadAuditRecorder {
    private final AuditService audit;

    public AdminInvoiceReadAuditRecorder(AuditService audit) {
        this.audit = audit;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordSearch(String administrator, int page, int size, int itemCount) {
        audit.record(administrator, "ADMIN_INVOICE_SEARCH_VIEWED", "BILLING_INVOICE_LIST",
                "ALL", "SUCCESS", null,
                "page=" + page + ";size=" + size + ";items=" + itemCount);
    }
}
