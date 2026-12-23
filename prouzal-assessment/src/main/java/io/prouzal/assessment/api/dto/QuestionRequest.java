package io.prouzal.assessment.api.dto;
import io.prouzal.assessment.domain.model.QuestionType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;
public record QuestionRequest(@NotBlank @Size(max=2000) String prompt,@NotNull QuestionType type,@Positive int points,@Positive int order,@NotEmpty List<@Valid OptionRequest> options) {}
