package io.prouzal.billing.api;

import io.prouzal.kernel.audit.AuditService;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class AdminInvoiceReadAuditRecorderTest {
    @Test
    void recordsOnlyActorAndPaginationMetadata() {
        AuditService audit = mock(AuditService.class);
        AdminInvoiceReadAuditRecorder recorder = new AdminInvoiceReadAuditRecorder(audit);

        recorder.recordSearch("admin-subject", 4, 25, 8);

        verify(audit).record("admin-subject", "ADMIN_INVOICE_SEARCH_VIEWED",
                "BILLING_INVOICE_LIST", "ALL", "SUCCESS", null,
                "page=4;size=25;items=8");
    }
}
