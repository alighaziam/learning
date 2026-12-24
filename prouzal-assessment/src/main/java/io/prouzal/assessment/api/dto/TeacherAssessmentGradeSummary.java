package io.prouzal.assessment.api.dto;

import java.math.BigDecimal;

/** Assessment-owned grade aggregate for one learner in one course. */
public record TeacherAssessmentGradeSummary(String learnerSubject, String courseId,
                                             long assessmentCount, long earnedPoints,
                                             long totalPoints, BigDecimal percentage) {}
