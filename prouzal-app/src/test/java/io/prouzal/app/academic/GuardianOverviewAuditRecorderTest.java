package io.prouzal.app.academic;

import io.prouzal.kernel.audit.AuditService;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class GuardianOverviewAuditRecorderTest {
    @Test
    void recordsOverviewAccessAgainstRelationshipWithoutLearnerDetails() {
        AuditService audit = mock(AuditService.class);
        GuardianOverviewAuditRecorder recorder = new GuardianOverviewAuditRecorder(audit);

        recorder.recordRead("guardian-subject", "guardian-link-id");

        verify(audit).record("guardian-subject", "GUARDIAN_LEARNER_OVERVIEW_VIEWED",
                "GUARDIAN_LINK", "guardian-link-id", "SUCCESS", null, "scope=learner-overview");
    }
}
