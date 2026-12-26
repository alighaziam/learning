package io.prouzal.learning.api.dto;

import java.time.Instant;

public record MathGameSessionResponse(
        String id,
        int grade,
        int score,
        int durationSeconds,
        Instant completedAt) {
}
