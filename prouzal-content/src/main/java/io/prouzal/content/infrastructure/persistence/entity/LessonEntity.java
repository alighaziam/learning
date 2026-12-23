package io.prouzal.content.infrastructure.persistence.entity;
import io.prouzal.content.domain.model.LessonStatus;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
@Entity @Table(name="CONTENT_LESSONS",uniqueConstraints={@UniqueConstraint(name="UK_CONTENT_LESSON_COURSE_SLUG",columnNames={"COURSE_ID","SLUG"}),@UniqueConstraint(name="UK_CONTENT_LESSON_COURSE_ORDER",columnNames={"COURSE_ID","LESSON_ORDER"})})
public class LessonEntity {
 @Id @Column(name="ID",length=36,nullable=false,updatable=false) private String id;
 @Column(name="COURSE_ID",length=36,nullable=false,updatable=false) private String courseId;
 @Column(name="TITLE",length=180,nullable=false) private String title;
 @Column(name="SLUG",length=180,nullable=false) private String slug;
 @Column(name="SUMMARY",length=1000) private String summary;
 @Column(name="BODY",length=16000) private String body;
 @Column(name="LESSON_ORDER",nullable=false) private int order;
 @Enumerated(EnumType.STRING) @Column(name="STATUS",length=20,nullable=false) private LessonStatus status;
 @Column(name="CREATED_AT",nullable=false,updatable=false) private Instant createdAt;
 @Column(name="UPDATED_AT",nullable=false) private Instant updatedAt;
 @Version @Column(name="VERSION",nullable=false) private long version;
 protected LessonEntity(){}
 public LessonEntity(String courseId,String title,String slug,String summary,String body,int order,Instant now){this.id=UUID.randomUUID().toString();this.courseId=courseId;this.title=title;this.slug=slug;this.summary=summary;this.body=body;this.order=order;this.status=LessonStatus.DRAFT;this.createdAt=now;this.updatedAt=now;}
 public void update(String title,String slug,String summary,String body,int order,Instant now){if(status==LessonStatus.ARCHIVED)throw new IllegalStateException("Archived lessons cannot be edited");this.title=title;this.slug=slug;this.summary=summary;this.body=body;this.order=order;this.updatedAt=now;}
 public void changeStatus(LessonStatus next,Instant now){if(next==null)throw new IllegalArgumentException("Lesson status is required");if(status==LessonStatus.ARCHIVED&&next!=LessonStatus.ARCHIVED)throw new IllegalStateException("Archived lessons cannot be reactivated");status=next;updatedAt=now;}
 public String getId(){return id;} public String getCourseId(){return courseId;} public String getTitle(){return title;} public String getSlug(){return slug;} public String getSummary(){return summary;} public String getBody(){return body;} public int getOrder(){return order;} public LessonStatus getStatus(){return status;} public Instant getCreatedAt(){return createdAt;} public Instant getUpdatedAt(){return updatedAt;} public long getVersion(){return version;}
}