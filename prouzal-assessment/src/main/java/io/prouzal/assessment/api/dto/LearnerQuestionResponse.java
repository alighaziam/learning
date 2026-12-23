package io.prouzal.assessment.api.dto;
import io.prouzal.assessment.domain.model.QuestionType;
import java.util.List;
public record LearnerQuestionResponse(String id,String prompt,QuestionType type,int points,int order,List<LearnerOptionResponse> options) {}
