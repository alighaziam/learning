package io.prouzal.app.academic;

import io.prouzal.kernel.audit.AuditService;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class GuardianLinkReadAuditRecorderTest {
    @Test
    void recordsRelationshipCollectionReadsWithoutGuardianOrLearnerIdentifiers() {
        AuditService audit = mock(AuditService.class);
        GuardianLinkReadAuditRecorder recorder = new GuardianLinkReadAuditRecorder(audit);

        recorder.recordRead("guardian-subject", "GUARDIAN_ACTIVE_CHILDREN_VIEWED",
                "guardian-active-children", 2);

        verify(audit).record("guardian-subject", "GUARDIAN_ACTIVE_CHILDREN_VIEWED",
                "GUARDIAN_LINK_COLLECTION", "SELF", "SUCCESS", null,
                "scope=guardian-active-children;items=2");
    }
}
