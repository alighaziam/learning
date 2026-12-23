package io.prouzal.assessment.application.port;

public interface EnrollmentAccess {
    boolean canAccess(String learnerSubject, String courseId);
}
