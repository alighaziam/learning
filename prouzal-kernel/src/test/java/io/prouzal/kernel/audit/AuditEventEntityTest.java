package io.prouzal.kernel.audit;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AuditEventEntityTest {

    @Test
    void createsImmutableIdentityAndCapturesAuditDimensions() {
        Instant occurredAt = Instant.parse("2026-12-31T10:00:00Z");

        AuditEventEntity event = AuditEventEntity.create("admin-subject", "user.role.changed",
                "USER", "user-123", "SUCCESS", "request-456", "{\"role\":\"TEACHER\"}", occurredAt);

        assertThat(event.getId()).isNotBlank();
        assertThat(event.isNew()).isTrue();
        assertThat(event.getActorSubject()).isEqualTo("admin-subject");
        assertThat(event.getAction()).isEqualTo("user.role.changed");
        assertThat(event.getEntityType()).isEqualTo("USER");
        assertThat(event.getEntityId()).isEqualTo("user-123");
        assertThat(event.getOutcome()).isEqualTo("SUCCESS");
        assertThat(event.getRequestId()).isEqualTo("request-456");
        assertThat(event.getOccurredAt()).isEqualTo(occurredAt);
    }

    @Test
    void rejectsInvalidOutcomeAndOversizedDetails() {
        assertThatThrownBy(() -> AuditEventEntity.create("admin", "user.updated", "USER",
                "123", "PENDING", null, null, Instant.now()))
                .isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> AuditEventEntity.create("admin", "user.updated", "USER",
                "123", "SUCCESS", null, "x".repeat(16001), Instant.now()))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
