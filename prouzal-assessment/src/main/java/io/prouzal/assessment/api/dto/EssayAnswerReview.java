package io.prouzal.assessment.api.dto;
public record EssayAnswerReview(String questionId,String prompt,int maximumPoints,String answerText,Integer awardedPoints,String feedback) {}
