package io.prouzal.kernel.audit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AuditServiceTest {
    private static final Instant NOW = Instant.parse("2027-01-01T00:00:00Z");

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    @Test
    void usesExplicitRequestIdWhenProvided() {
        var repository = mock(AuditEventRepository.class);
        var service = new AuditService(repository, Clock.fixed(NOW, ZoneOffset.UTC));

        service.record("actor", "USER_UPDATED", "USER", "user-1", "SUCCESS",
                "explicit-request-id", "safe details");

        var event = capture(repository);
        assertThat(event.getRequestId()).isEqualTo("explicit-request-id");
        assertThat(event.getOccurredAt()).isEqualTo(NOW);
    }

    @Test
    void fallsBackToRequestIdFromMdcWhenCallerDoesNotProvideOne() {
        var repository = mock(AuditEventRepository.class);
        var service = new AuditService(repository, Clock.fixed(NOW, ZoneOffset.UTC));
        MDC.put("requestId", "request-from-filter");

        service.record("actor", "ENROLLMENT_STATUS_CHANGED", "ENROLLMENT", "enrollment-1",
                "SUCCESS", null, "from=ACTIVE;to=CANCELLED");

        assertThat(capture(repository).getRequestId()).isEqualTo("request-from-filter");
    }

    @Test
    void leavesRequestIdNullOutsideAnHttpRequest() {
        var repository = mock(AuditEventRepository.class);
        var service = new AuditService(repository, Clock.fixed(NOW, ZoneOffset.UTC));

        service.record("actor", "COURSE_CREATED", "COURSE", "course-1",
                "SUCCESS", null, "from=NONE;to=DRAFT");

        assertThat(capture(repository).getRequestId()).isNull();
    }

    private AuditEventEntity capture(AuditEventRepository repository) {
        var captor = org.mockito.ArgumentCaptor.forClass(AuditEventEntity.class);
        verify(repository).save(captor.capture());
        return captor.getValue();
    }
}
