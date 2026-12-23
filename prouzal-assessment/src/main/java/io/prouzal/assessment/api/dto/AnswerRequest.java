package io.prouzal.assessment.api.dto;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Set;
public record AnswerRequest(@NotEmpty @Size(max=20) Set<@NotBlank @Size(max=36) String> selectedOptionIds) {}
