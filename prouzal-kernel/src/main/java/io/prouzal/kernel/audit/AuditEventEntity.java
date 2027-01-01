package io.prouzal.kernel.audit;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import org.springframework.data.domain.Persistable;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "AUDIT_EVENTS", indexes = {
        @Index(name = "IX_AUDIT_ACTOR_TIME", columnList = "ACTOR_SUBJECT,OCCURRED_AT"),
        @Index(name = "IX_AUDIT_ENTITY_TIME", columnList = "ENTITY_TYPE,ENTITY_ID,OCCURRED_AT"),
        @Index(name = "IX_AUDIT_ACTION_TIME", columnList = "ACTION,OCCURRED_AT")
})
public class AuditEventEntity implements Persistable<String> {

    @Id
    @Column(name = "ID", length = 36, nullable = false)
    private String id;

    @Column(name = "ACTOR_SUBJECT", length = 255)
    private String actorSubject;

    @Column(name = "ACTION", length = 120, nullable = false)
    private String action;

    @Column(name = "ENTITY_TYPE", length = 80, nullable = false)
    private String entityType;

    @Column(name = "ENTITY_ID", length = 120, nullable = false)
    private String entityId;

    @Column(name = "OUTCOME", length = 20, nullable = false)
    private String outcome;

    @Column(name = "REQUEST_ID", length = 100)
    private String requestId;

    @Lob
    @Column(name = "DETAILS")
    private String details;

    @Column(name = "OCCURRED_AT", nullable = false)
    private Instant occurredAt;

    protected AuditEventEntity() {
    }

    public static AuditEventEntity create(String actorSubject, String action, String entityType,
                                          String entityId, String outcome, String requestId,
                                          String details, Instant occurredAt) {
        requireText(action, "action", 120);
        requireText(entityType, "entityType", 80);
        requireText(entityId, "entityId", 120);
        requireText(outcome, "outcome", 20);
        if (occurredAt == null) {
            throw new IllegalArgumentException("occurredAt is required");
        }
        if (actorSubject != null && actorSubject.length() > 255) {
            throw new IllegalArgumentException("actorSubject exceeds 255 characters");
        }
        if (requestId != null && requestId.length() > 100) {
            throw new IllegalArgumentException("requestId exceeds 100 characters");
        }
        if (details != null && details.length() > 16000) {
            throw new IllegalArgumentException("details exceeds 16000 characters");
        }
        if (!outcome.equals("SUCCESS") && !outcome.equals("FAILURE")) {
            throw new IllegalArgumentException("outcome must be SUCCESS or FAILURE");
        }

        AuditEventEntity event = new AuditEventEntity();
        event.id = UUID.randomUUID().toString();
        event.actorSubject = actorSubject;
        event.action = action;
        event.entityType = entityType;
        event.entityId = entityId;
        event.outcome = outcome;
        event.requestId = requestId;
        event.details = details;
        event.occurredAt = occurredAt;
        return event;
    }

    private static void requireText(String value, String field, int maxLength) {
        if (value == null || value.isBlank() || value.length() > maxLength) {
            throw new IllegalArgumentException(field + " is required and must not exceed " + maxLength + " characters");
        }
    }

    @Override
    public String getId() { return id; }

    @Override
    @Transient
    public boolean isNew() { return true; }
    public String getActorSubject() { return actorSubject; }
    public String getAction() { return action; }
    public String getEntityType() { return entityType; }
    public String getEntityId() { return entityId; }
    public String getOutcome() { return outcome; }
    public String getRequestId() { return requestId; }
    public String getDetails() { return details; }
    public Instant getOccurredAt() { return occurredAt; }
}
