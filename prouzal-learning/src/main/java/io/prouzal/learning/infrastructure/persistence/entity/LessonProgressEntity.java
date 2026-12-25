package io.prouzal.learning.infrastructure.persistence.entity;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.NumericBooleanConverter;
import java.sql.Types;
import java.time.Instant;
import java.util.UUID;
@Entity @Table(name="LEARNING_LESSON_PROGRESS",uniqueConstraints=@UniqueConstraint(name="UK_LEARNING_PROGRESS_ENROLLMENT_LESSON",columnNames={"ENROLLMENT_ID","LESSON_ID"}))
public class LessonProgressEntity {
 @Id @Column(name="ID",length=36,nullable=false,updatable=false) private String id;
 @Column(name="ENROLLMENT_ID",length=36,nullable=false,updatable=false) private String enrollmentId;
 @Column(name="LESSON_ID",length=100,nullable=false,updatable=false) private String lessonId;
 @JdbcTypeCode(Types.NUMERIC) @Convert(converter=NumericBooleanConverter.class) @Column(name="COMPLETED",nullable=false) private boolean completed;
 @Column(name="LAST_POSITION_SECONDS",nullable=false) private long lastPositionSeconds;
 @Column(name="UPDATED_AT",nullable=false) private Instant updatedAt;
 @Version @Column(name="VERSION",nullable=false) private long version;
 protected LessonProgressEntity() {}
 public LessonProgressEntity(String enrollmentId,String lessonId,long position,boolean completed,Instant now){this.id=UUID.randomUUID().toString();this.enrollmentId=enrollmentId;this.lessonId=lessonId;this.lastPositionSeconds=position;this.completed=completed;this.updatedAt=now;}
 public void update(long position,boolean completed,Instant now){this.lastPositionSeconds=position;this.completed=completed;this.updatedAt=now;}
 public String getLessonId(){return lessonId;} public boolean isCompleted(){return completed;} public long getLastPositionSeconds(){return lastPositionSeconds;} public Instant getUpdatedAt(){return updatedAt;}
}
