package io.prouzal.assessment.api.dto;
import java.util.List;
public record QuestionPageResponse(List<QuestionResponse> content,int page,int size,long totalElements,int totalPages) {}
