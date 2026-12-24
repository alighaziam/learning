package io.prouzal.learning.infrastructure.persistence.entity;

import io.prouzal.learning.domain.model.EnrollmentStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Append-only status transition record. It intentionally contains no learner identity.
 */
@Entity
@Table(name = "LEARNING_ENROLLMENT_STATUS_HISTORY")
public class EnrollmentStatusHistoryEntity {
    @Id
    @Column(name = "ID", length = 36, nullable = false, updatable = false)
    private String id;

    @Column(name = "ENROLLMENT_ID", length = 36, nullable = false, updatable = false)
    private String enrollmentId;

    @Column(name = "COURSE_ID", length = 36, nullable = false, updatable = false)
    private String courseId;

    @Column(name = "OFFERING_ID", length = 36, updatable = false)
    private String offeringId;

    @Enumerated(EnumType.STRING)
    @Column(name = "STATUS", length = 20, nullable = false, updatable = false)
    private EnrollmentStatus status;

    @Column(name = "EFFECTIVE_AT", nullable = false, updatable = false)
    private Instant effectiveAt;

    protected EnrollmentStatusHistoryEntity() {
    }

    public EnrollmentStatusHistoryEntity(String enrollmentId, String courseId, String offeringId,
                                         EnrollmentStatus status, Instant effectiveAt) {
        this.id = UUID.randomUUID().toString();
        this.enrollmentId = enrollmentId;
        this.courseId = courseId;
        this.offeringId = offeringId;
        this.status = status;
        this.effectiveAt = effectiveAt;
    }

    public String getId() { return id; }
    public String getEnrollmentId() { return enrollmentId; }
    public String getCourseId() { return courseId; }
    public String getOfferingId() { return offeringId; }
    public EnrollmentStatus getStatus() { return status; }
    public Instant getEffectiveAt() { return effectiveAt; }
}
