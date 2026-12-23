package io.prouzal.content.api.dto;
import jakarta.validation.constraints.*;
public record LessonRequest(@NotBlank @Size(max=180) String title,@NotBlank @Pattern(regexp="[a-z0-9]+(?:-[a-z0-9]+)*") @Size(max=180) String slug,@Size(max=1000) String summary,@Size(max=16000) String body,@Min(1) int order){}