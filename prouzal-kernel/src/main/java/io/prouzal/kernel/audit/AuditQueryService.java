package io.prouzal.kernel.audit;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
public class AuditQueryService {

    private final AuditEventRepository repository;

    public AuditQueryService(AuditEventRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public Page<AuditEventEntity> search(Filter filter, Pageable pageable) {
        Specification<AuditEventEntity> specification = (root, query, criteria) -> criteria.conjunction();
        specification = andIfPresent(specification, exact("actorSubject", filter.actorSubject()));
        specification = andIfPresent(specification, exact("action", filter.action()));
        specification = andIfPresent(specification, exact("entityType", filter.entityType()));
        specification = andIfPresent(specification, exact("entityId", filter.entityId()));
        specification = andIfPresent(specification, exact("outcome", filter.outcome()));
        specification = andIfPresent(specification, exact("requestId", filter.requestId()));
        if (filter.from() != null) {
            specification = specification.and((root, query, criteria) ->
                    criteria.greaterThanOrEqualTo(root.get("occurredAt"), filter.from()));
        }
        if (filter.to() != null) {
            specification = specification.and((root, query, criteria) ->
                    criteria.lessThanOrEqualTo(root.get("occurredAt"), filter.to()));
        }
        return repository.findAll(specification, pageable);
    }

    private Specification<AuditEventEntity> andIfPresent(
            Specification<AuditEventEntity> current, Specification<AuditEventEntity> next) {
        return next == null ? current : current.and(next);
    }

    private Specification<AuditEventEntity> exact(String field, String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = value.trim();
        return (root, query, criteria) -> criteria.equal(root.get(field), normalized);
    }

    public record Filter(String actorSubject, String action, String entityType, String entityId,
                         String outcome, String requestId, Instant from, Instant to) {
    }
}
