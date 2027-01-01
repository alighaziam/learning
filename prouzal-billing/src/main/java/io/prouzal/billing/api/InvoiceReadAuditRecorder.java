package io.prouzal.billing.api;

import io.prouzal.kernel.audit.AuditService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Audits access to learner billing information without copying invoice amounts,
 * descriptions, search terms, or payment details into the audit record.
 */
@Service
public class InvoiceReadAuditRecorder {
    private final AuditService audit;

    public InvoiceReadAuditRecorder(AuditService audit) {
        this.audit = audit;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordListRead(String learnerSubject, int page, int size, int itemCount) {
        audit.record(learnerSubject, "LEARNER_INVOICES_VIEWED", "BILLING_ACCOUNT",
                "SELF", "SUCCESS", null,
                "page=" + page + ";size=" + size + ";items=" + itemCount);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordInvoiceRead(String learnerSubject, String invoiceId) {
        audit.record(learnerSubject, "LEARNER_INVOICE_VIEWED", "INVOICE",
                invoiceId, "SUCCESS", null, "scope=owned-invoice");
    }
}
