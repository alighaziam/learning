package io.prouzal.assessment.api.dto;
import java.util.List;
public record LearnerQuestionPageResponse(List<LearnerQuestionResponse> content,int page,int size,long totalElements,int totalPages) {}
