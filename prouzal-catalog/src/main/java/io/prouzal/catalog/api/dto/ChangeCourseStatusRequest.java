package io.prouzal.catalog.api.dto;

import io.prouzal.catalog.domain.model.CourseStatus;
import jakarta.validation.constraints.NotNull;

public record ChangeCourseStatusRequest(@NotNull CourseStatus status) {
}
