package io.prouzal.learning.api.dto;

import java.util.List;

public record MathGameSessionPageResponse(
        List<MathGameSessionResponse> items,
        int page,
        int size,
        long totalElements,
        int totalPages) {
}
