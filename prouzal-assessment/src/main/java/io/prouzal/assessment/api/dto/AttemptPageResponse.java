package io.prouzal.assessment.api.dto;
import java.util.List;
public record AttemptPageResponse(List<AttemptResponse> content,int page,int size,long totalElements,int totalPages) {}
