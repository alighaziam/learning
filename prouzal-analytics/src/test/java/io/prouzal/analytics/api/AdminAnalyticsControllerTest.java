package io.prouzal.analytics.api;

import io.prouzal.analytics.application.AnalyticsQueryService;
import io.prouzal.analytics.application.AnalyticsSummary;
import io.prouzal.analytics.application.EducationalAnalyticsSummary;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class AdminAnalyticsControllerTest {

    private final AnalyticsQueryService analytics = mock(AnalyticsQueryService.class);
    private final AdminAnalyticsController controller = new AdminAnalyticsController(analytics);

    @Test
    void delegatesEventSummaryForRequestedTimeRange() {
        Instant from = Instant.parse("2026-01-01T00:00:00Z");
        Instant to = Instant.parse("2026-01-02T00:00:00Z");
        AnalyticsSummary expected = mock(AnalyticsSummary.class);
        when(analytics.summary(from, to)).thenReturn(expected);

        var result = controller.events(from, to);

        assertThat(result).isSameAs(expected);
        verify(analytics).summary(from, to);
        verifyNoMoreInteractions(analytics);
    }

    @Test
    void delegatesEducationalSummaryForRequestedTimeRange() {
        Instant from = Instant.parse("2026-02-01T00:00:00Z");
        Instant to = Instant.parse("2026-02-08T00:00:00Z");
        EducationalAnalyticsSummary expected = mock(EducationalAnalyticsSummary.class);
        when(analytics.educationalSummary(from, to)).thenReturn(expected);

        var result = controller.education(from, to);

        assertThat(result).isSameAs(expected);
        verify(analytics).educationalSummary(from, to);
        verifyNoMoreInteractions(analytics);
    }

    @Test
    void requiresAdminRoleAndMethodParameterValidation() {
        PreAuthorize authorization = AdminAnalyticsController.class.getAnnotation(PreAuthorize.class);

        assertThat(authorization).isNotNull();
        assertThat(authorization.value()).isEqualTo("hasRole('ADMIN')");
        assertThat(AdminAnalyticsController.class.isAnnotationPresent(Validated.class)).isTrue();
    }
}
