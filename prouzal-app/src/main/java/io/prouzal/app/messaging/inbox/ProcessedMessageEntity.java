package io.prouzal.app.messaging.inbox;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "PROCESSED_MESSAGES")
public class ProcessedMessageEntity {
    @Id
    @Column(name = "EVENT_ID", length = 36, nullable = false)
    private String eventId;

    @Column(name = "EVENT_TYPE", length = 150, nullable = false)
    private String eventType;

    @Column(name = "PROCESSED_AT", nullable = false)
    private Instant processedAt;

    protected ProcessedMessageEntity() {
    }

    private ProcessedMessageEntity(String eventId, String eventType, Instant processedAt) {
        if (eventId == null || eventId.isBlank() || eventType == null || eventType.isBlank()) {
            throw new IllegalArgumentException("Event id and type are required");
        }
        this.eventId = eventId;
        this.eventType = eventType;
        this.processedAt = processedAt;
    }

    public static ProcessedMessageEntity received(String eventId, String eventType, Instant now) {
        return new ProcessedMessageEntity(eventId, eventType, now);
    }

    public String getEventId() { return eventId; }
    public String getEventType() { return eventType; }
    public Instant getProcessedAt() { return processedAt; }
}
