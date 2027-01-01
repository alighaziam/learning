package io.prouzal.app.admin;

import io.prouzal.kernel.audit.AuditService;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class IdentityAdminAuditRecorderTest {

    private final AuditService audit = mock(AuditService.class);
    private final IdentityAdminAuditRecorder recorder = new IdentityAdminAuditRecorder(audit);

    @Test
    void recordsIntentWithoutIncludingPersonalOrCredentialData() {
        recorder.recordIntent("admin-subject", "IDENTITY_USER_PASSWORD_RESET", "user-123");

        verify(audit).record("admin-subject", "IDENTITY_USER_PASSWORD_RESET", "IDENTITY",
                "user-123", "SUCCESS", null, "phase=INTENT");
    }

    @Test
    void recordsSuccessfulAndFailedExternalOutcomes() {
        recorder.recordOutcome("admin-subject", "IDENTITY_USER_UPDATE", "user-123", true);
        recorder.recordOutcome("admin-subject", "IDENTITY_USER_UPDATE", "user-456", false);

        verify(audit).record("admin-subject", "IDENTITY_USER_UPDATE", "IDENTITY",
                "user-123", "SUCCESS", null, "phase=OUTCOME");
        verify(audit).record("admin-subject", "IDENTITY_USER_UPDATE", "IDENTITY",
                "user-456", "FAILURE", null, "phase=OUTCOME; externalOperation=FAILED_OR_PARTIAL");
    }

    @Test
    void commitsEachAuditPhaseInItsOwnTransaction() throws Exception {
        var intent = IdentityAdminAuditRecorder.class.getMethod("recordIntent", String.class, String.class, String.class)
                .getAnnotation(Transactional.class);
        var outcome = IdentityAdminAuditRecorder.class.getMethod("recordOutcome", String.class, String.class, String.class, boolean.class)
                .getAnnotation(Transactional.class);

        assertThat(intent.propagation()).isEqualTo(Propagation.REQUIRES_NEW);
        assertThat(outcome.propagation()).isEqualTo(Propagation.REQUIRES_NEW);
    }
}
