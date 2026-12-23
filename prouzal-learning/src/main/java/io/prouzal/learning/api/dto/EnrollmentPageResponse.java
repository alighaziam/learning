package io.prouzal.learning.api.dto;
import java.util.List;
public record EnrollmentPageResponse(List<EnrollmentResponse> items,int page,int size,long totalElements,int totalPages) {}
