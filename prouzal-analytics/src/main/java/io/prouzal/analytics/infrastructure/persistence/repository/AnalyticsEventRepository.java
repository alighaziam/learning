package io.prouzal.analytics.infrastructure.persistence.repository;
import io.prouzal.analytics.infrastructure.persistence.entity.AnalyticsEventEntity;
import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
public interface AnalyticsEventRepository extends JpaRepository<AnalyticsEventEntity,String>{
 interface EventTypeCount{String getEventType();long getEventCount();}
 boolean existsByEventId(String eventId);
 long countByReceivedAtGreaterThanEqualAndReceivedAtLessThan(Instant from,Instant to);
 long countByEventTypeAndReceivedAtGreaterThanEqualAndReceivedAtLessThan(String eventType,Instant from,Instant to);
 @Query("select count(distinct e.aggregateId) from AnalyticsEventEntity e where e.eventType = :eventType and e.receivedAt >= :from and e.receivedAt < :to")
 long countDistinctAggregateIdByEventTypeAndReceivedAtGreaterThanEqualAndReceivedAtLessThan(
         @Param("eventType") String eventType,@Param("from") Instant from,@Param("to") Instant to);
 @Query("select e.eventType as eventType,count(e) as eventCount from AnalyticsEventEntity e where e.receivedAt >= :from and e.receivedAt < :to group by e.eventType order by e.eventType")
 List<EventTypeCount> countByTypeBetween(@Param("from") Instant from,@Param("to") Instant to);
}