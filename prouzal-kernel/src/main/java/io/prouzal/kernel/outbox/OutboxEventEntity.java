package io.prouzal.kernel.outbox;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
@Entity
@Table(name="OUTBOX_EVENTS",indexes={@Index(name="IX_OUTBOX_PENDING",columnList="STATUS,CREATED_AT")})
public class OutboxEventEntity{
 @Id @Column(name="ID",length=36,nullable=false) private String id;
 @Column(name="AGGREGATE_TYPE",length=100,nullable=false) private String aggregateType;
 @Column(name="AGGREGATE_ID",length=100,nullable=false) private String aggregateId;
 @Column(name="EVENT_TYPE",length=150,nullable=false) private String eventType;
 @Lob @Column(name="PAYLOAD",nullable=false) private String payload;
 @Column(name="CREATED_AT",nullable=false) private Instant createdAt;
 @Enumerated(EnumType.STRING) @Column(name="STATUS",length=16,nullable=false) private OutboxStatus status;
 @Column(name="PUBLISHED_AT") private Instant publishedAt;
 @Column(name="NEXT_ATTEMPT_AT") private Instant nextAttemptAt;
 @Column(name="ATTEMPTS",nullable=false) private int attempts;
 @Column(name="LAST_ERROR",length=1000) private String lastError;
 @Version @Column(name="VERSION",nullable=false) private long version;
 protected OutboxEventEntity(){}
 public static OutboxEventEntity pending(String aggregateType,String aggregateId,String eventType,String payload,Instant now){
  if(aggregateType==null||aggregateType.isBlank()||aggregateId==null||aggregateId.isBlank()||eventType==null||eventType.isBlank()||payload==null)throw new IllegalArgumentException("Outbox event fields are required");
  OutboxEventEntity e=new OutboxEventEntity();e.id=UUID.randomUUID().toString();e.aggregateType=aggregateType;e.aggregateId=aggregateId;e.eventType=eventType;e.payload=payload;e.createdAt=now;e.status=OutboxStatus.PENDING;return e;
 }
 public void markPublished(Instant now){if(status==OutboxStatus.PUBLISHED)return;status=OutboxStatus.PUBLISHED;publishedAt=now;lastError=null;nextAttemptAt=null;}
 public void recordFailure(String error,Instant retryAt){attempts++;lastError=error==null?"Publish failed":error.substring(0,Math.min(error.length(),1000));if(attempts>=12){status=OutboxStatus.FAILED;nextAttemptAt=null;}else{nextAttemptAt=retryAt;}}
 public String getId(){return id;}public String getAggregateType(){return aggregateType;}public String getAggregateId(){return aggregateId;}public String getEventType(){return eventType;}public String getPayload(){return payload;}public Instant getCreatedAt(){return createdAt;}public OutboxStatus getStatus(){return status;}public Instant getPublishedAt(){return publishedAt;}public Instant getNextAttemptAt(){return nextAttemptAt;}public int getAttempts(){return attempts;}public String getLastError(){return lastError;}
}
