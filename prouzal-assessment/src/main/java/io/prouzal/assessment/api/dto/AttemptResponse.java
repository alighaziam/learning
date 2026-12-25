package io.prouzal.assessment.api.dto;
import io.prouzal.assessment.domain.model.AttemptStatus;
import java.time.Instant;
public record AttemptResponse(String id,String assessmentId,AttemptStatus status,Instant startedAt,Instant expiresAt,Instant submittedAt,boolean timedOut,int earnedPoints,int totalPoints,int scorePercent,Boolean passed,long version) {}
