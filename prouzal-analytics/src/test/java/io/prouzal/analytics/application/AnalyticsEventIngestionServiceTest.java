package io.prouzal.analytics.application;

import io.prouzal.analytics.infrastructure.persistence.entity.AnalyticsEventEntity;
import io.prouzal.analytics.infrastructure.persistence.repository.AnalyticsEventRepository;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AnalyticsEventIngestionServiceTest {
    private final AnalyticsEventRepository repository = mock(AnalyticsEventRepository.class);
    private final AnalyticsEventIngestionService service = new AnalyticsEventIngestionService(repository);

    @Test
    void storesNewEventsAndTreatsDuplicateDeliveryAsIdempotent() {
        Instant now = Instant.parse("2026-12-25T10:00:00Z");
        when(repository.existsByEventId("event-1")).thenReturn(false, true);

        assertThat(service.ingest("event-1", "lesson.progress.recorded", "ENROLLMENT", "enrollment-1", now))
                .isTrue();
        assertThat(service.ingest("event-1", "lesson.progress.recorded", "ENROLLMENT", "enrollment-1", now))
                .isFalse();
        verify(repository).save(any(AnalyticsEventEntity.class));
    }

    @Test
    void rejectsIncompleteEventMetadata() {
        assertThatThrownBy(() -> service.ingest(" ", "type", "aggregate", "id", Instant.now()))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(repository);
    }
}
