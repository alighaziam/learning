package io.prouzal.assessment.api.dto;
import io.prouzal.assessment.domain.model.QuestionType;
import java.util.List;
public record QuestionResponse(String id,String assessmentId,String prompt,QuestionType type,int points,int order,List<OptionResponse> options,long version) {}
