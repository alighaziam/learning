package io.prouzal.app.admin;

import io.prouzal.kernel.audit.AuditEventEntity;
import io.prouzal.kernel.audit.AuditQueryService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.Set;

@RestController
@Validated
@PreAuthorize("hasRole('ADMIN')")
@RequestMapping("/api/v1/admin/audit-events")
public class AdminAuditController {

    private static final Set<String> SORTS = Set.of("occurredAt", "action", "entityType", "outcome");

    private final AuditQueryService queries;

    public AdminAuditController(AuditQueryService queries) {
        this.queries = queries;
    }

    @GetMapping
    public Page<AuditEventResponse> search(
            @RequestParam(required = false) @Size(max = 255) String actorSubject,
            @RequestParam(required = false) @Size(max = 120) String action,
            @RequestParam(required = false) @Size(max = 80) String entityType,
            @RequestParam(required = false) @Size(max = 120) String entityId,
            @RequestParam(required = false) @Size(max = 20) String outcome,
            @RequestParam(required = false) @Size(max = 100) String requestId,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(defaultValue = "occurredAt") String sort,
            @RequestParam(defaultValue = "DESC") Sort.Direction direction) {
        if (!SORTS.contains(sort)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported audit sort field");
        }
        if (from != null && to != null && from.isAfter(to)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Audit date range is invalid");
        }
        var pageable = PageRequest.of(page, size, Sort.by(direction, sort).and(Sort.by("id")));
        var filter = new AuditQueryService.Filter(actorSubject, action, entityType, entityId,
                outcome, requestId, from, to);
        return queries.search(filter, pageable).map(AdminAuditController::response);
    }

    private static AuditEventResponse response(AuditEventEntity event) {
        return new AuditEventResponse(event.getId(), event.getActorSubject(), event.getAction(),
                event.getEntityType(), event.getEntityId(), event.getOutcome(), event.getRequestId(),
                event.getDetails(), event.getOccurredAt());
    }

    public record AuditEventResponse(String id, String actorSubject, String action, String entityType,
                                     String entityId, String outcome, String requestId,
                                     String details, Instant occurredAt) {
    }
}
