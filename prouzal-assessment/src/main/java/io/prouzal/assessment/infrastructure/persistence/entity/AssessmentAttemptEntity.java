package io.prouzal.assessment.infrastructure.persistence.entity;
import io.prouzal.assessment.domain.model.AttemptStatus;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.NumericBooleanConverter;
import java.sql.Types;
import java.time.Instant;
import java.util.UUID;
@Entity @Table(name="ASSESSMENT_ATTEMPTS",indexes=@Index(name="IX_ASSESSMENT_ATTEMPT_LEARNER",columnList="LEARNER_SUBJECT,ASSESSMENT_ID"))
public class AssessmentAttemptEntity {
 @Id @Column(name="ID",length=36,nullable=false,updatable=false) private String id;
 @Column(name="ASSESSMENT_ID",length=36,nullable=false,updatable=false) private String assessmentId;
 @Column(name="LEARNER_SUBJECT",length=255,nullable=false,updatable=false) private String learnerSubject;
 @Column(name="OFFERING_ID",length=36,updatable=false) private String offeringId;
 @Enumerated(EnumType.STRING) @Column(name="STATUS",length=20,nullable=false) private AttemptStatus status;
 @Column(name="STARTED_AT",nullable=false,updatable=false) private Instant startedAt;
 @Column(name="EXPIRES_AT") private Instant expiresAt;
 @JdbcTypeCode(Types.NUMERIC) @Convert(converter=NumericBooleanConverter.class) @Column(name="TIMED_OUT",nullable=false) private boolean timedOut;
 @Column(name="SUBMITTED_AT") private Instant submittedAt;
 @Column(name="EARNED_POINTS") private int earnedPoints;
 @Column(name="TOTAL_POINTS") private int totalPoints;
 @Column(name="SCORE_PERCENT") private int scorePercent;
 @JdbcTypeCode(Types.NUMERIC) @Convert(converter=NumericBooleanConverter.class) @Column(name="PASSED") private Boolean passed;
 @Version @Column(name="VERSION",nullable=false) private long version;
 protected AssessmentAttemptEntity(){}
 public AssessmentAttemptEntity(String assessmentId,String learnerSubject,Instant now){this(assessmentId,learnerSubject,null,now);}
 public AssessmentAttemptEntity(String assessmentId,String learnerSubject,String offeringId,Instant now){this(assessmentId,learnerSubject,offeringId,now,null);}
 public AssessmentAttemptEntity(String assessmentId,String learnerSubject,String offeringId,Instant now,Instant expiresAt){this.id=UUID.randomUUID().toString();this.assessmentId=assessmentId;this.learnerSubject=learnerSubject;this.offeringId=offeringId;this.status=AttemptStatus.IN_PROGRESS;this.startedAt=now;this.expiresAt=expiresAt;}
 public void awaitReview(int earned,int total,Instant now){if(status!=AttemptStatus.IN_PROGRESS)throw new IllegalStateException("Attempt is not in progress");if(total<=0)throw new IllegalArgumentException("Assessment has no scorable points");this.earnedPoints=earned;this.totalPoints=total;this.scorePercent=0;this.passed=null;this.submittedAt=now;this.status=AttemptStatus.AWAITING_REVIEW;}
 public void submit(int earned,int total,int percent,boolean passed,Instant now){if(status==AttemptStatus.SUBMITTED)return;if(total<=0)throw new IllegalArgumentException("Assessment has no scorable points");this.earnedPoints=earned;this.totalPoints=total;this.scorePercent=percent;this.passed=passed;if(this.submittedAt==null)this.submittedAt=now;this.status=AttemptStatus.SUBMITTED;}
 public void markTimedOut(){this.timedOut=true;}
 public String getId(){return id;} public Instant getExpiresAt(){return expiresAt;} public boolean isTimedOut(){return timedOut;} public String getAssessmentId(){return assessmentId;} public String getLearnerSubject(){return learnerSubject;} public String getOfferingId(){return offeringId;} public AttemptStatus getStatus(){return status;} public Instant getStartedAt(){return startedAt;} public Instant getSubmittedAt(){return submittedAt;} public int getEarnedPoints(){return earnedPoints;} public int getTotalPoints(){return totalPoints;} public int getScorePercent(){return scorePercent;} public Boolean getPassed(){return passed;} public long getVersion(){return version;}
}
