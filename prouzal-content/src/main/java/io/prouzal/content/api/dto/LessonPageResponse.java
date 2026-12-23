package io.prouzal.content.api.dto;
import java.util.List;
public record LessonPageResponse(List<LessonResponse> items,int page,int size,long totalElements,int totalPages){}