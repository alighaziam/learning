package io.prouzal.catalog.api.dto;

import io.prouzal.catalog.domain.model.CourseStatus;

import java.time.Instant;

public record CourseResponse(
        String id,
        String title,
        String slug,
        String summary,
        CourseStatus status,
        Instant createdAt,
        Instant updatedAt,
        long version
) {
}
