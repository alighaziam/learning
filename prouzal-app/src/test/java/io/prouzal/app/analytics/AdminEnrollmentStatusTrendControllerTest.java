package io.prouzal.app.analytics;

import io.prouzal.learning.api.dto.EnrollmentStatusTrend;
import io.prouzal.learning.application.LearningService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminEnrollmentStatusTrendControllerTest {
    @Mock LearningService learning;
    @InjectMocks AdminEnrollmentStatusTrendController controller;

    @Test
    void returnsDailyEnrollmentStatusTransitions() {
        Instant from = Instant.parse("2026-01-01T00:00:00Z");
        Instant to = Instant.parse("2026-01-08T00:00:00Z");
        var expected = List.of(new EnrollmentStatusTrend(LocalDate.parse("2026-01-02"), 4, 2, 1));
        when(learning.enrollmentStatusTrends(from, to)).thenReturn(expected);

        assertThat(controller.enrollmentStatusTrends(from, to)).isEqualTo(expected);
        verify(learning).enrollmentStatusTrends(from, to);
    }

    @Test
    void rejectsInvalidRangeBeforeCallingLearning() {
        Instant from = Instant.parse("2026-01-08T00:00:00Z");
        Instant to = Instant.parse("2026-01-01T00:00:00Z");

        assertThatThrownBy(() -> controller.enrollmentStatusTrends(from, to))
                .isInstanceOf(ResponseStatusException.class);
        verifyNoInteractions(learning);
    }
}
