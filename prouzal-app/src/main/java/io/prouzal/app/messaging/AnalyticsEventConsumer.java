package io.prouzal.app.messaging;

import io.prouzal.analytics.application.AnalyticsEventIngestionService;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
public class AnalyticsEventConsumer {
    private final AnalyticsEventIngestionService events;

    public AnalyticsEventConsumer(AnalyticsEventIngestionService events) {
        this.events = events;
    }

    @RabbitListener(queues = "${prouzal.messaging.analytics-queue:prouzal.analytics.events}")
    public void consume(Message message) {
        var properties = message.getMessageProperties();
        String id = properties.getMessageId();
        Object type = properties.getHeaders().get("eventType");
        Object aggregateType = properties.getHeaders().get("aggregateType");
        Object aggregateId = properties.getHeaders().get("aggregateId");
        if (blank(id) || !(type instanceof String eventType) || blank(eventType)
                || !(aggregateType instanceof String at) || blank(at)
                || !(aggregateId instanceof String ai) || blank(ai)) {
            throw new AmqpRejectAndDontRequeueException("Invalid event metadata for analytics");
        }
        events.ingest(id, eventType, at, ai, Instant.now());
    }

    private boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
