package io.prouzal.kernel.outbox;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class OutboxEventEntityTest {
    @Test
    void retriesPendingEventsAndMovesToTerminalFailureAfterTwelveAttempts() {
        var now = Instant.parse("2026-12-23T08:00:00Z");
        var event = OutboxEventEntity.pending("COURSE", "course-1", "course.published", "{}", now);

        for (int attempt = 1; attempt < 12; attempt++) {
            event.recordFailure("broker unavailable", now.plusSeconds(attempt));
            assertEquals(OutboxStatus.PENDING, event.getStatus());
            assertEquals(attempt, event.getAttempts());
            assertEquals(now.plusSeconds(attempt), event.getNextAttemptAt());
        }

        event.recordFailure("broker unavailable", now.plusSeconds(12));

        assertEquals(OutboxStatus.FAILED, event.getStatus());
        assertEquals(12, event.getAttempts());
        assertNull(event.getNextAttemptAt());
        assertEquals("broker unavailable", event.getLastError());
    }

    @Test
    void publishingClearsRetryMetadataAndIsIdempotent() {
        var now = Instant.parse("2026-12-23T08:00:00Z");
        var event = OutboxEventEntity.pending("COURSE", "course-1", "course.published", "{}", now);
        event.recordFailure("temporary failure", now.plusSeconds(10));

        event.markPublished(now.plusSeconds(11));
        event.markPublished(now.plusSeconds(12));

        assertEquals(OutboxStatus.PUBLISHED, event.getStatus());
        assertEquals(now.plusSeconds(11), event.getPublishedAt());
        assertNull(event.getNextAttemptAt());
        assertNull(event.getLastError());
        assertEquals(1, event.getAttempts());
    }

    @Test
    void rejectsIncompleteEventData() {
        var now = Instant.parse("2026-12-23T08:00:00Z");
        assertThrows(IllegalArgumentException.class,
                () -> OutboxEventEntity.pending(" ", "course-1", "course.published", "{}", now));
        assertThrows(IllegalArgumentException.class,
                () -> OutboxEventEntity.pending("COURSE", "course-1", "course.published", null, now));
    }
}
