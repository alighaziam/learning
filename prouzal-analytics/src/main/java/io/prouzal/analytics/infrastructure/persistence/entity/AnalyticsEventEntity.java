package io.prouzal.analytics.infrastructure.persistence.entity;
import jakarta.persistence.*;
import java.time.Instant;
@Entity @Table(name="ANALYTICS_EVENTS",indexes={@Index(name="IX_ANALYTICS_EVENT_TIME",columnList="RECEIVED_AT"),@Index(name="IX_ANALYTICS_EVENT_TYPE_TIME",columnList="EVENT_TYPE,RECEIVED_AT")})
public class AnalyticsEventEntity {
 @Id @Column(name="EVENT_ID",length=36,nullable=false,updatable=false) private String eventId;
 @Column(name="EVENT_TYPE",length=150,nullable=false,updatable=false) private String eventType;
 @Column(name="AGGREGATE_TYPE",length=100,nullable=false,updatable=false) private String aggregateType;
 @Column(name="AGGREGATE_ID",length=100,nullable=false,updatable=false) private String aggregateId;
 @Column(name="RECEIVED_AT",nullable=false,updatable=false) private Instant receivedAt;
 protected AnalyticsEventEntity(){}
 private AnalyticsEventEntity(String id,String type,String at,String aid,Instant time){if(blank(id)||blank(type)||blank(at)||blank(aid)||time==null)throw new IllegalArgumentException("Analytics event metadata is required");eventId=id;eventType=type;aggregateType=at;aggregateId=aid;receivedAt=time;}
 private static boolean blank(String s){return s==null||s.isBlank();}
 public static AnalyticsEventEntity received(String id,String type,String at,String aid,Instant time){return new AnalyticsEventEntity(id,type,at,aid,time);}
 public String getEventId(){return eventId;} public String getEventType(){return eventType;} public String getAggregateType(){return aggregateType;} public String getAggregateId(){return aggregateId;} public Instant getReceivedAt(){return receivedAt;}
}