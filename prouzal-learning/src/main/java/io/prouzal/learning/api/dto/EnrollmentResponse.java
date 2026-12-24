package io.prouzal.learning.api.dto;
import io.prouzal.learning.domain.model.EnrollmentStatus;
import java.time.Instant;
public record EnrollmentResponse(String id,String courseId,String offeringId,EnrollmentStatus status,String lastLessonId,long completedLessons,Instant enrolledAt,Instant updatedAt,long version) {}
