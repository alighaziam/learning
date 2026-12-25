package io.prouzal.assessment.api.dto;
import jakarta.validation.constraints.*;
public record EssayGradeRequest(@NotBlank @Size(max=36) String questionId,@PositiveOrZero int awardedPoints,@Size(max=2000) String feedback) {}
