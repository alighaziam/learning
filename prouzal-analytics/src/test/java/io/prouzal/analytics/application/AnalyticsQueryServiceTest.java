package io.prouzal.analytics.application;

import io.prouzal.analytics.infrastructure.persistence.repository.AnalyticsEventRepository;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class AnalyticsQueryServiceTest {
    private final AnalyticsEventRepository events = mock(AnalyticsEventRepository.class);
    private final AnalyticsQueryService service = new AnalyticsQueryService(events);

    @Test
    void summarizesEducationEventsWithoutExposingLearnerIdentity() {
        Instant from = Instant.parse("2026-12-01T00:00:00Z");
        Instant to = Instant.parse("2026-12-08T00:00:00Z");
        when(events.countByEventTypeAndReceivedAtGreaterThanEqualAndReceivedAtLessThan("enrollment.created", from, to)).thenReturn(12L);
        when(events.countByEventTypeAndReceivedAtGreaterThanEqualAndReceivedAtLessThan("enrollment.completed", from, to)).thenReturn(4L);
        when(events.countDistinctAggregateIdByEventTypeAndReceivedAtGreaterThanEqualAndReceivedAtLessThan("lesson.progress.recorded", from, to)).thenReturn(7L);
        when(events.countByEventTypeAndReceivedAtGreaterThanEqualAndReceivedAtLessThan("lesson.progress.recorded", from, to)).thenReturn(31L);
        when(events.countDistinctAggregateIdByEventTypeAndReceivedAtGreaterThanEqualAndReceivedAtLessThan("assessment.attempt.started", from, to)).thenReturn(9L);
        when(events.countDistinctAggregateIdByEventTypeAndReceivedAtGreaterThanEqualAndReceivedAtLessThan("assessment.attempt.submitted", from, to)).thenReturn(6L);

        var result = service.educationalSummary(from, to);

        assertThat(result.enrollmentCreatedEvents()).isEqualTo(12);
        assertThat(result.enrollmentCompletedEvents()).isEqualTo(4);
        assertThat(result.activeEnrollmentsWithProgress()).isEqualTo(7);
        assertThat(result.lessonProgressEvents()).isEqualTo(31);
        assertThat(result.assessmentAttemptsStarted()).isEqualTo(9);
        assertThat(result.assessmentAttemptsSubmitted()).isEqualTo(6);
        verify(events, never()).findAll();
    }
}
