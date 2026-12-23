package io.prouzal.catalog.api.dto;

import java.util.List;

public record CoursePageResponse(
        List<CourseResponse> content,
        int page,
        int size,
        long totalElements,
        int totalPages
) {
}
