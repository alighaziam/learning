package io.prouzal.assessment.api.dto;
import jakarta.validation.constraints.*;
public record AssessmentRequest(@NotBlank @Size(max=180) String title,@Size(max=2000) String description,@Min(0) @Max(100) int passingScorePercent,@Min(0) int maxAttempts,@Min(0) @Max(480) int durationMinutes) {
 public AssessmentRequest(String title,String description,int passingScorePercent,int maxAttempts){this(title,description,passingScorePercent,maxAttempts,0);}
}
