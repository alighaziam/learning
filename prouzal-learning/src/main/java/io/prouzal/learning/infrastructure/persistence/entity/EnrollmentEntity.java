package io.prouzal.learning.infrastructure.persistence.entity;
import io.prouzal.learning.domain.model.EnrollmentStatus;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
@Entity @Table(name="LEARNING_ENROLLMENTS", uniqueConstraints=@UniqueConstraint(name="UK_LEARNING_ENROLLMENT_USER_COURSE",columnNames={"LEARNER_SUBJECT","COURSE_ID"}))
public class EnrollmentEntity {
 @Id @Column(name="ID",length=36,nullable=false,updatable=false) private String id;
 @Column(name="LEARNER_SUBJECT",length=255,nullable=false,updatable=false) private String learnerSubject;
 @Column(name="COURSE_ID",length=36,nullable=false,updatable=false) private String courseId;
 @Column(name="OFFERING_ID",length=36,updatable=false) private String offeringId;
 @Enumerated(EnumType.STRING) @Column(name="STATUS",length=20,nullable=false) private EnrollmentStatus status;
 @Column(name="LAST_LESSON_ID",length=100) private String lastLessonId;
 @Column(name="ENROLLED_AT",nullable=false,updatable=false) private Instant enrolledAt;
 @Column(name="UPDATED_AT",nullable=false) private Instant updatedAt;
 @Version @Column(name="VERSION",nullable=false) private long version;
 protected EnrollmentEntity() {}
 public EnrollmentEntity(String subject,String courseId,Instant now){this(subject,courseId,null,now);}
 public EnrollmentEntity(String subject,String courseId,String offeringId,Instant now){this.id=UUID.randomUUID().toString();this.learnerSubject=subject;this.courseId=courseId;this.offeringId=offeringId;this.status=EnrollmentStatus.ACTIVE;this.enrolledAt=now;this.updatedAt=now;}
 public void complete(Instant now){if(status==EnrollmentStatus.CANCELLED)throw new IllegalStateException("Cancelled enrollment cannot be completed");if(status!=EnrollmentStatus.COMPLETED){this.status=EnrollmentStatus.COMPLETED;this.updatedAt=now;}}
 public void cancel(Instant now){if(status==EnrollmentStatus.COMPLETED)throw new IllegalStateException("Completed enrollment cannot be cancelled");if(status!=EnrollmentStatus.CANCELLED){this.status=EnrollmentStatus.CANCELLED;this.updatedAt=now;}}
 public void reactivate(Instant now){if(status==EnrollmentStatus.CANCELLED){this.status=EnrollmentStatus.ACTIVE;this.updatedAt=now;}}
 public void recordProgress(String lessonId,boolean completed,Instant now){if(status==EnrollmentStatus.CANCELLED)throw new IllegalStateException("Progress cannot be changed for a cancelled enrollment");if(status==EnrollmentStatus.COMPLETED)throw new IllegalStateException("Progress cannot be changed for a completed enrollment");this.lastLessonId=lessonId;this.updatedAt=now;}
 public String getId(){return id;} public String getLearnerSubject(){return learnerSubject;} public String getCourseId(){return courseId;} public String getOfferingId(){return offeringId;} public EnrollmentStatus getStatus(){return status;} public String getLastLessonId(){return lastLessonId;} public Instant getEnrolledAt(){return enrolledAt;} public Instant getUpdatedAt(){return updatedAt;} public long getVersion(){return version;}
}
