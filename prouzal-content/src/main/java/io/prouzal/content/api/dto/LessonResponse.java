package io.prouzal.content.api.dto;
import io.prouzal.content.domain.model.LessonStatus;
import java.time.Instant;
public record LessonResponse(String id,String courseId,String title,String slug,String summary,String body,int order,LessonStatus status,Instant createdAt,Instant updatedAt,long version){}