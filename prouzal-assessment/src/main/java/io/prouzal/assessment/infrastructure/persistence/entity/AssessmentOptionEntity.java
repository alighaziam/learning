package io.prouzal.assessment.infrastructure.persistence.entity;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.NumericBooleanConverter;
import java.sql.Types;
import java.util.UUID;
@Entity @Table(name="ASSESSMENT_OPTIONS",uniqueConstraints=@UniqueConstraint(name="UK_ASSESSMENT_OPTION_ORDER",columnNames={"QUESTION_ID","OPTION_ORDER"}))
public class AssessmentOptionEntity {
 @Id @Column(name="ID",length=36,nullable=false,updatable=false) private String id;
 @Column(name="QUESTION_ID",length=36,nullable=false,updatable=false) private String questionId;
 @Column(name="OPTION_TEXT",length=500,nullable=false) private String text;
 @JdbcTypeCode(Types.NUMERIC) @Convert(converter=NumericBooleanConverter.class) @Column(name="IS_CORRECT",nullable=false) private boolean correct;
 @Column(name="OPTION_ORDER",nullable=false) private int order;
 protected AssessmentOptionEntity(){}
 public AssessmentOptionEntity(String questionId,String text,boolean correct,int order){this.id=UUID.randomUUID().toString();this.questionId=questionId;this.text=text;this.correct=correct;this.order=order;}
 public String getId(){return id;} public String getQuestionId(){return questionId;} public String getText(){return text;} public boolean isCorrect(){return correct;} public int getOrder(){return order;}
}
