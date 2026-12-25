package io.prouzal.kernel.outbox;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class OutboxServiceTest {

    @Test
    void appendsPendingEventWithSuppliedAggregateAndPayload() {
        var repository = mock(OutboxEventRepository.class);
        var service = new OutboxService(repository);

        service.append("COURSE", "course-1", "course.created", "{\"courseId\":\"course-1\"}");

        var captor = ArgumentCaptor.forClass(OutboxEventEntity.class);
        verify(repository).save(captor.capture());
        var event = captor.getValue();
        assertThat(event.getAggregateType()).isEqualTo("COURSE");
        assertThat(event.getAggregateId()).isEqualTo("course-1");
        assertThat(event.getEventType()).isEqualTo("course.created");
        assertThat(event.getPayload()).isEqualTo("{\"courseId\":\"course-1\"}");
        assertThat(event.getStatus()).isEqualTo(OutboxStatus.PENDING);
        assertThat(event.getCreatedAt()).isNotNull();
        assertThat(event.getId()).isNotBlank();
        verifyNoMoreInteractions(repository);
    }
}
