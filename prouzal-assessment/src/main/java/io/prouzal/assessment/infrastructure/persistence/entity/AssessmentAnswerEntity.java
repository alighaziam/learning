package io.prouzal.assessment.infrastructure.persistence.entity;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
@Entity @Table(name="ASSESSMENT_ANSWERS",uniqueConstraints=@UniqueConstraint(name="UK_ASSESSMENT_ANSWER_QUESTION",columnNames={"ATTEMPT_ID","QUESTION_ID"}))
public class AssessmentAnswerEntity {
 @Id @Column(name="ID",length=36,nullable=false,updatable=false) private String id;
 @Column(name="ATTEMPT_ID",length=36,nullable=false,updatable=false) private String attemptId;
 @Column(name="QUESTION_ID",length=36,nullable=false,updatable=false) private String questionId;
 @ElementCollection(fetch=FetchType.EAGER) @CollectionTable(name="ASSESSMENT_ANSWER_OPTIONS",joinColumns=@JoinColumn(name="ANSWER_ID")) @Column(name="OPTION_ID",length=36,nullable=false) private Set<String> selectedOptionIds=new HashSet<>();
 @Column(name="ANSWER_TEXT",length=4000) private String textAnswer;
 @Column(name="MANUAL_SCORE") private Integer manualScore;
 @Column(name="TEACHER_FEEDBACK",length=2000) private String teacherFeedback;
 @Column(name="UPDATED_AT",nullable=false) private Instant updatedAt;
 protected AssessmentAnswerEntity(){}
 public AssessmentAnswerEntity(String attemptId,String questionId,Set<String> selected,Instant now){this(attemptId,questionId,selected,null,now);}
 public AssessmentAnswerEntity(String attemptId,String questionId,Set<String> selected,String textAnswer,Instant now){this.id=UUID.randomUUID().toString();this.attemptId=attemptId;this.questionId=questionId;this.selectedOptionIds=new HashSet<>(selected==null?Set.of():selected);this.textAnswer=textAnswer;this.updatedAt=now;}
 public void update(Set<String> selected,Instant now){update(selected,null,now);}
 public void update(Set<String> selected,String text,Instant now){selectedOptionIds.clear();if(selected!=null)selectedOptionIds.addAll(selected);textAnswer=text;manualScore=null;teacherFeedback=null;updatedAt=now;}
 public void grade(int score,String feedback,Instant now){manualScore=score;teacherFeedback=feedback;updatedAt=now;}
 public String getId(){return id;} public String getAttemptId(){return attemptId;} public String getQuestionId(){return questionId;} public Set<String> getSelectedOptionIds(){return Set.copyOf(selectedOptionIds);} public String getTextAnswer(){return textAnswer;} public Integer getManualScore(){return manualScore;} public String getTeacherFeedback(){return teacherFeedback;} public Instant getUpdatedAt(){return updatedAt;}
}