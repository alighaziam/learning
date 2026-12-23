package io.prouzal.learning.api.dto;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
public record RecordLessonProgressRequest(@NotBlank @Size(max=100) String lessonId,@PositiveOrZero long positionSeconds,boolean completed) {}
