package io.prouzal.app.messaging;

import io.prouzal.kernel.outbox.OutboxEventRepository;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.concurrent.TimeUnit;

@Component
public class OutboxPublisher {
    private final OutboxEventRepository repository;
    private final RabbitTemplate rabbit;

    @Value("${prouzal.messaging.exchange:prouzal.events}")
    private String exchange;

    @Value("${prouzal.messaging.publisher-confirm-timeout-ms:10000}")
    private long confirmTimeoutMs;

    public OutboxPublisher(OutboxEventRepository repository, RabbitTemplate rabbit) {
        this.repository = repository;
        this.rabbit = rabbit;
    }

    @Scheduled(fixedDelayString = "${prouzal.messaging.outbox-poll-ms:1000}")
    @Transactional
    public void publishBatch() {
        var events = repository.lockPending(Instant.now(), PageRequest.of(0, 50));
        for (var event : events) {
            try {
                var correlation = new CorrelationData(event.getId());
                rabbit.convertAndSend(exchange, event.getEventType(), event.getPayload(), message -> {
                    message.getMessageProperties().setMessageId(event.getId());
                    message.getMessageProperties().setHeader("eventType", event.getEventType());
                    message.getMessageProperties().setHeader("aggregateType", event.getAggregateType());
                    message.getMessageProperties().setHeader("aggregateId", event.getAggregateId());
                    return message;
                }, correlation);

                var confirm = correlation.getFuture().get(confirmTimeoutMs, TimeUnit.MILLISECONDS);
                if (!confirm.isAck()) {
                    throw new IllegalStateException("RabbitMQ rejected the outbox message: " + confirm.getReason());
                }
                if (correlation.getReturned() != null) {
                    throw new IllegalStateException("RabbitMQ returned the outbox message because it was unroutable");
                }
                event.markPublished(Instant.now());
            } catch (Exception ex) {
                long delaySeconds = Math.min(3600L, 1L << Math.min(event.getAttempts(), 11));
                String reason = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
                event.recordFailure(reason, Instant.now().plusSeconds(delaySeconds));
            }
        }
    }
}
