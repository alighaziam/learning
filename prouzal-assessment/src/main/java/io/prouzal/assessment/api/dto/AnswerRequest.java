package io.prouzal.assessment.api.dto;
import jakarta.validation.constraints.Size;
import java.util.Set;
public record AnswerRequest(@Size(max=20) Set<@Size(max=36) String> selectedOptionIds,@Size(max=4000) String textAnswer) {
 public AnswerRequest(Set<String> selectedOptionIds){this(selectedOptionIds,null);}
}
