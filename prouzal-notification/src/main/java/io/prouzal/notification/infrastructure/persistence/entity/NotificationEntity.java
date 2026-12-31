package io.prouzal.notification.infrastructure.persistence.entity;

import io.prouzal.notification.domain.model.NotificationStatus;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name="NOTIFICATIONS",uniqueConstraints=@UniqueConstraint(name="UK_NOTIFICATION_IDEMPOTENCY",columnNames="IDEMPOTENCY_KEY"),
 indexes={@Index(name="IX_NOTIFICATION_RECIPIENT",columnList="RECIPIENT_SUBJECT,CREATED_AT"),
 @Index(name="IX_NOTIFICATION_STATUS",columnList="STATUS,NEXT_ATTEMPT_AT")})
public class NotificationEntity {
 @Id @Column(name="ID",length=36,nullable=false) private String id;
 @Column(name="RECIPIENT_SUBJECT",length=255,nullable=false) private String recipientSubject;
 @Column(name="CHANNEL",length=20,nullable=false) private String channel;
 @Column(name="TEMPLATE_KEY",length=120,nullable=false) private String templateKey;
 @Lob @Column(name="PAYLOAD",nullable=false) private String payload;
 @Column(name="IDEMPOTENCY_KEY",length=120,nullable=false) private String idempotencyKey;
 @Enumerated(EnumType.STRING) @Column(name="STATUS",length=16,nullable=false) private NotificationStatus status;
 @Column(name="ATTEMPTS",nullable=false) private int attempts;
 @Column(name="NEXT_ATTEMPT_AT") private Instant nextAttemptAt;
 @Column(name="CLAIMED_AT") private Instant claimedAt;
 @Column(name="CLAIM_TOKEN",length=36) private String claimToken;
 @Column(name="LAST_ERROR",length=1000) private String lastError;
 @Column(name="CREATED_AT",nullable=false) private Instant createdAt;
 @Column(name="SENT_AT") private Instant sentAt;
 @Column(name="READ_AT") private Instant readAt;
 @Version @Column(name="VERSION",nullable=false) private long version;
 protected NotificationEntity(){}
 public static NotificationEntity pending(String recipient,String channel,String template,String payload,String key,Instant now){
  if(recipient==null||recipient.isBlank()||channel==null||!java.util.Set.of("EMAIL","SMS","IN_APP","PUSH").contains(channel))
   throw new IllegalArgumentException("Recipient and supported channel are required");
  if(template==null||template.isBlank()||payload==null||key==null||key.isBlank())throw new IllegalArgumentException("Template, payload and idempotency key are required");
  NotificationEntity n=new NotificationEntity();n.id=UUID.randomUUID().toString();n.recipientSubject=recipient;n.channel=channel;
  n.templateKey=template;n.payload=payload;n.idempotencyKey=key;n.status=NotificationStatus.PENDING;n.attempts=0;n.createdAt=now;return n;
 }
 public String markSending(Instant now){
  if(status!=NotificationStatus.PENDING&&status!=NotificationStatus.FAILED)throw new IllegalStateException("Notification is not claimable");
  status=NotificationStatus.SENDING;claimedAt=now;claimToken=UUID.randomUUID().toString();nextAttemptAt=null;return claimToken;
 }
 public void markSent(Instant now){
  if(status!=NotificationStatus.SENDING)throw new IllegalStateException("Notification is not sending");
  status=NotificationStatus.SENT;sentAt=now;nextAttemptAt=null;claimedAt=null;claimToken=null;lastError=null;
 }
 public void markFailed(String error,Instant retryAt){
  if(status!=NotificationStatus.SENDING)throw new IllegalStateException("Notification is not sending");
  attempts++;lastError=error==null?"Delivery failed":error.substring(0,Math.min(error.length(),1000));
  nextAttemptAt=retryAt;claimedAt=null;claimToken=null;status=NotificationStatus.FAILED;
 }
 public void retryManually(){
  if(status!=NotificationStatus.FAILED||nextAttemptAt!=null)throw new IllegalStateException("Only terminal failed notifications can be retried manually");
  status=NotificationStatus.PENDING;claimedAt=null;claimToken=null;nextAttemptAt=null;
 }
 public void markRead(Instant now){if(status!=NotificationStatus.SENT&&status!=NotificationStatus.READ)throw new IllegalStateException("Only sent notifications can be read");status=NotificationStatus.READ;if(readAt==null)readAt=now;}
 public String getId(){return id;} public String getRecipientSubject(){return recipientSubject;} public String getChannel(){return channel;}
 public String getTemplateKey(){return templateKey;} public String getPayload(){return payload;} public String getIdempotencyKey(){return idempotencyKey;}
 public NotificationStatus getStatus(){return status;} public int getAttempts(){return attempts;} public Instant getNextAttemptAt(){return nextAttemptAt;}
 public Instant getClaimedAt(){return claimedAt;} public String getClaimToken(){return claimToken;} public String getLastError(){return lastError;} public Instant getCreatedAt(){return createdAt;}
 public Instant getSentAt(){return sentAt;} public Instant getReadAt(){return readAt;}
}
