package io.prouzal.app.admin;

import io.prouzal.kernel.audit.AuditService;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class AdminListReadAuditRecorderTest {
    @Test
    void recordsOnlyPaginationMetadataAndNotSearchTermsOrRowData() {
        AuditService audit = mock(AuditService.class);
        AdminListReadAuditRecorder recorder = new AdminListReadAuditRecorder(audit);

        recorder.record("admin-subject", "ADMIN_ENROLLMENT_LIST_VIEWED", "ENROLLMENTS", 2, 25, 63);

        verify(audit).record("admin-subject", "ADMIN_ENROLLMENT_LIST_VIEWED", "ENROLLMENTS",
                "COLLECTION", "SUCCESS", null, "page=2;size=25;total=63");
    }
}
