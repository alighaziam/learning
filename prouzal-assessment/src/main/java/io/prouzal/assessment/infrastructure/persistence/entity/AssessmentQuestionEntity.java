package io.prouzal.assessment.infrastructure.persistence.entity;
import io.prouzal.assessment.domain.model.QuestionType;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
@Entity @Table(name="ASSESSMENT_QUESTIONS",uniqueConstraints=@UniqueConstraint(name="UK_ASSESSMENT_QUESTION_ORDER",columnNames={"ASSESSMENT_ID","QUESTION_ORDER"}))
public class AssessmentQuestionEntity {
 @Id @Column(name="ID",length=36,nullable=false,updatable=false) private String id;
 @Column(name="ASSESSMENT_ID",length=36,nullable=false,updatable=false) private String assessmentId;
 @Column(name="PROMPT",length=2000,nullable=false) private String prompt;
 @Enumerated(EnumType.STRING) @Column(name="QUESTION_TYPE",length=30,nullable=false) private QuestionType type;
 @Column(name="POINTS",nullable=false) private int points;
 @Column(name="QUESTION_ORDER",nullable=false) private int order;
 @Column(name="CREATED_AT",nullable=false,updatable=false) private Instant createdAt;
 @Column(name="UPDATED_AT",nullable=false) private Instant updatedAt;
 @Version @Column(name="VERSION",nullable=false) private long version;
 protected AssessmentQuestionEntity(){}
 public AssessmentQuestionEntity(String assessmentId,String prompt,QuestionType type,int points,int order,Instant now){this.id=UUID.randomUUID().toString();this.assessmentId=assessmentId;this.prompt=prompt;this.type=type;this.points=points;this.order=order;this.createdAt=now;this.updatedAt=now;}
 public void update(String prompt,QuestionType type,int points,int order,Instant now){this.prompt=prompt;this.type=type;this.points=points;this.order=order;this.updatedAt=now;}
 public String getId(){return id;} public String getAssessmentId(){return assessmentId;} public String getPrompt(){return prompt;} public QuestionType getType(){return type;} public int getPoints(){return points;} public int getOrder(){return order;} public Instant getCreatedAt(){return createdAt;} public Instant getUpdatedAt(){return updatedAt;} public long getVersion(){return version;}
}
