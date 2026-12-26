package io.prouzal.assessment.api.dto;
import io.prouzal.assessment.domain.model.AssessmentStatus;
import java.time.Instant;
public record AssessmentResponse(String id,String courseId,String title,String description,int passingScorePercent,int maxAttempts,int durationMinutes,AssessmentStatus status,Instant createdAt,Instant updatedAt,long version) {}
