package io.prouzal.learning.application.port;

/**
 * Application boundary for validating a learner's membership in an active classroom offering.
 * Learning stores the immutable offering ID but does not own the academic roster tables.
 */
public interface ClassroomOfferingAccess {
    boolean canEnroll(String learnerSubject, String courseId, String offeringId);
}
