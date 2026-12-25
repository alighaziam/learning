package io.prouzal.assessment.api.dto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;
public record GradeAttemptRequest(@NotEmpty List<@Valid EssayGradeRequest> grades) {}
