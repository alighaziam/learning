package io.prouzal.assessment.api.dto;
import io.prouzal.assessment.domain.model.AttemptStatus;
import java.util.List;
public record AttemptReviewResponse(String attemptId,String assessmentId,AttemptStatus status,int earnedPoints,int totalPoints,int scorePercent,Boolean passed,List<EssayAnswerReview> essayAnswers) {}
