package io.prouzal.analytics.application;

import io.prouzal.analytics.infrastructure.persistence.entity.AnalyticsEventEntity;
import io.prouzal.analytics.infrastructure.persistence.repository.AnalyticsEventRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
public class AnalyticsEventIngestionService {
    private final AnalyticsEventRepository events;

    public AnalyticsEventIngestionService(AnalyticsEventRepository events) {
        this.events = events;
    }

    @Transactional
    public boolean ingest(String eventId, String eventType, String aggregateType,
                          String aggregateId, Instant receivedAt) {
        if (blank(eventId) || blank(eventType) || blank(aggregateType) || blank(aggregateId)
                || receivedAt == null) {
            throw new IllegalArgumentException("Analytics event metadata is required");
        }
        if (events.existsByEventId(eventId)) return false;
        try {
            events.save(AnalyticsEventEntity.received(eventId, eventType, aggregateType, aggregateId, receivedAt));
            return true;
        } catch (DataIntegrityViolationException duplicate) {
            if (events.existsByEventId(eventId)) return false;
            throw duplicate;
        }
    }

    private boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
