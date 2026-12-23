package io.prouzal.app.messaging;

import io.prouzal.kernel.outbox.OutboxEventEntity;
import io.prouzal.kernel.outbox.OutboxEventRepository;
import io.prouzal.kernel.outbox.OutboxStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class OutboxPublisherTest {
    private OutboxEventRepository repository;
    private RabbitTemplate rabbit;
    private OutboxPublisher publisher;

    @BeforeEach
    void setUp() {
        repository = mock(OutboxEventRepository.class);
        rabbit = mock(RabbitTemplate.class);
        publisher = new OutboxPublisher(repository, rabbit);
        ReflectionTestUtils.setField(publisher, "exchange", "prouzal.events");
        ReflectionTestUtils.setField(publisher, "confirmTimeoutMs", 1000L);
    }

    @Test
    void marksEventPublishedOnlyAfterBrokerAck() {
        OutboxEventEntity event = event();
        when(repository.lockPending(any(Instant.class), any(PageRequest.class))).thenReturn(List.of(event));
        doAnswer(invocation -> {
            CorrelationData correlation = invocation.getArgument(4);
            correlation.getFuture().complete(new CorrelationData.Confirm(true, null));
            return null;
        }).when(rabbit).convertAndSend(eq("prouzal.events"), eq("notification.requested"),
                any(), any(), any(CorrelationData.class));

        publisher.publishBatch();

        assertEquals(OutboxStatus.PUBLISHED, event.getStatus());
        verify(rabbit).convertAndSend(eq("prouzal.events"), eq("notification.requested"),
                any(), any(), any(CorrelationData.class));
    }

    @Test
    void schedulesRetryWhenBrokerNacksEvent() {
        OutboxEventEntity event = event();
        when(repository.lockPending(any(Instant.class), any(PageRequest.class))).thenReturn(List.of(event));
        doAnswer(invocation -> {
            CorrelationData correlation = invocation.getArgument(4);
            correlation.getFuture().complete(new CorrelationData.Confirm(false, "broker rejected"));
            return null;
        }).when(rabbit).convertAndSend(eq("prouzal.events"), eq("notification.requested"),
                any(), any(), any(CorrelationData.class));

        publisher.publishBatch();

        assertEquals(OutboxStatus.PENDING, event.getStatus());
        assertEquals(1, event.getAttempts());
    }

    private OutboxEventEntity event() {
        return OutboxEventEntity.pending("NOTIFICATION", "notification-1",
                "notification.requested", "{\"notificationId\":\"notification-1\"}", Instant.now());
    }
}
