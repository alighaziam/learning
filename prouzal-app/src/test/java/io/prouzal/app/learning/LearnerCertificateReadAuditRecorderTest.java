package io.prouzal.app.learning;

import io.prouzal.kernel.audit.AuditService;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class LearnerCertificateReadAuditRecorderTest {
    @Test
    void recordsOnlyActorAndCertificateCount() {
        AuditService audit = mock(AuditService.class);
        LearnerCertificateReadAuditRecorder recorder = new LearnerCertificateReadAuditRecorder(audit);

        recorder.record("learner-subject", 3);

        verify(audit).record("learner-subject", "LEARNER_CERTIFICATE_LIST_VIEWED",
                "LEARNER_CERTIFICATES", "COLLECTION", "SUCCESS", null, "count=3");
    }
}
