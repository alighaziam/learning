package io.prouzal.learning.api.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

public record RecordMathGameSessionRequest(
        @Min(1) @Max(6) int grade,
        @Min(0) @Max(10) int score,
        @Min(0) @Max(3600) int durationSeconds) {
}
