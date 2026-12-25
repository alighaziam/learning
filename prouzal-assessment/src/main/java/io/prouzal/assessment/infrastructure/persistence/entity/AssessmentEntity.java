package io.prouzal.assessment.infrastructure.persistence.entity;
import io.prouzal.assessment.domain.model.AssessmentStatus;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
@Entity @Table(name="ASSESSMENTS",indexes=@Index(name="IX_ASSESSMENT_COURSE_STATUS",columnList="COURSE_ID,STATUS"))
public class AssessmentEntity {
 @Id @Column(name="ID",length=36,nullable=false,updatable=false) private String id;
 @Column(name="COURSE_ID",length=36,nullable=false,updatable=false) private String courseId;
 @Column(name="TITLE",length=180,nullable=false) private String title;
 @Column(name="DESCRIPTION",length=2000) private String description;
 @Column(name="PASSING_SCORE_PERCENT",nullable=false) private int passingScorePercent;
 @Column(name="MAX_ATTEMPTS",nullable=false) private int maxAttempts;
 @Column(name="DURATION_MINUTES",nullable=false) private int durationMinutes;
 @Enumerated(EnumType.STRING) @Column(name="STATUS",length=20,nullable=false) private AssessmentStatus status;
 @Column(name="CREATED_AT",nullable=false,updatable=false) private Instant createdAt;
 @Column(name="UPDATED_AT",nullable=false) private Instant updatedAt;
 @Version @Column(name="VERSION",nullable=false) private long version;
 protected AssessmentEntity(){}
 public AssessmentEntity(String courseId,String title,String description,int passingScorePercent,int maxAttempts,Instant now){this(courseId,title,description,passingScorePercent,maxAttempts,0,now);}
 public AssessmentEntity(String courseId,String title,String description,int passingScorePercent,int maxAttempts,int durationMinutes,Instant now){if(passingScorePercent<0||passingScorePercent>100||maxAttempts<0||durationMinutes<0||durationMinutes>480)throw new IllegalArgumentException("Invalid assessment scoring, attempt or duration policy");this.id=UUID.randomUUID().toString();this.courseId=courseId;this.title=title;this.description=description;this.passingScorePercent=passingScorePercent;this.maxAttempts=maxAttempts;this.durationMinutes=durationMinutes;this.status=AssessmentStatus.DRAFT;this.createdAt=now;this.updatedAt=now;}
 public void update(String title,String description,int pass,int maxAttempts,Instant now){update(title,description,pass,maxAttempts,durationMinutes,now);}
 public void update(String title,String description,int pass,int maxAttempts,int durationMinutes,Instant now){ensureDraft();if(pass<0||pass>100||maxAttempts<0||durationMinutes<0||durationMinutes>480)throw new IllegalArgumentException("Invalid assessment scoring, attempt or duration policy");this.title=title;this.description=description;this.passingScorePercent=pass;this.maxAttempts=maxAttempts;this.durationMinutes=durationMinutes;this.updatedAt=now;}
 public void publish(Instant now){if(status==AssessmentStatus.ARCHIVED)throw new IllegalStateException("Archived assessment cannot be published");status=AssessmentStatus.PUBLISHED;updatedAt=now;}
 public void archive(Instant now){if(status==AssessmentStatus.ARCHIVED)return;status=AssessmentStatus.ARCHIVED;updatedAt=now;}
 public void ensureDraft(){if(status!=AssessmentStatus.DRAFT)throw new IllegalStateException("Only draft assessments can be changed");}
 public String getId(){return id;} public String getCourseId(){return courseId;} public String getTitle(){return title;} public String getDescription(){return description;} public int getPassingScorePercent(){return passingScorePercent;} public int getMaxAttempts(){return maxAttempts;} public int getDurationMinutes(){return durationMinutes;} public AssessmentStatus getStatus(){return status;} public Instant getCreatedAt(){return createdAt;} public Instant getUpdatedAt(){return updatedAt;} public long getVersion(){return version;}
}
