package io.prouzal.learning.api.dto;
import java.time.Instant;
public record LessonProgressResponse(String lessonId,boolean completed,long positionSeconds,Instant updatedAt) {}
