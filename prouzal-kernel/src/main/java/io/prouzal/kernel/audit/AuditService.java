package io.prouzal.kernel.audit;

import org.springframework.beans.factory.annotation.Autowired;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;

@Service
public class AuditService {

    private final AuditEventRepository repository;
    private final Clock clock;

    @Autowired
    public AuditService(AuditEventRepository repository) {
        this(repository, Clock.systemUTC());
    }

    AuditService(AuditEventRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    /**
     * Persists an audit record in the caller's transaction. A failed business
     * transaction therefore cannot leave a success audit record behind.
     * Callers must never include passwords, tokens, credentials or payment data
     * in details.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public AuditEventEntity record(String actorSubject, String action, String entityType,
                                   String entityId, String outcome, String requestId, String details) {
        String effectiveRequestId = requestId != null ? requestId : MDC.get("requestId");
        return repository.save(AuditEventEntity.create(actorSubject, action, entityType,
                entityId, outcome, effectiveRequestId, details, clock.instant()));
    }
}
