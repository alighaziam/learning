package io.prouzal.assessment.api.dto;
import java.util.List;
public record AssessmentPageResponse(List<AssessmentResponse> content,int page,int size,long totalElements,int totalPages) {}
