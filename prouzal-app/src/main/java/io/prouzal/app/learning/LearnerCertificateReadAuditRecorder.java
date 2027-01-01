package io.prouzal.app.learning;

import io.prouzal.kernel.audit.AuditService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Records access to a learner's certificate collection without copying certificate data. */
@Service
public class LearnerCertificateReadAuditRecorder {
    private final AuditService audit;

    public LearnerCertificateReadAuditRecorder(AuditService audit) {
        this.audit = audit;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(String actor, int certificateCount) {
        audit.record(actor, "LEARNER_CERTIFICATE_LIST_VIEWED", "LEARNER_CERTIFICATES",
                "COLLECTION", "SUCCESS", null, "count=" + certificateCount);
    }
}
