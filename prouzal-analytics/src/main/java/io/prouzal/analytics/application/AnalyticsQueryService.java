package io.prouzal.analytics.application;
import io.prouzal.analytics.infrastructure.persistence.repository.AnalyticsEventRepository;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
@Service public class AnalyticsQueryService{
 private final AnalyticsEventRepository events;
 public AnalyticsQueryService(AnalyticsEventRepository events){this.events=events;}
 @Transactional(readOnly=true) public AnalyticsSummary summary(Instant from,Instant to){
  validateRange(from,to);
  long total=events.countByReceivedAtGreaterThanEqualAndReceivedAtLessThan(from,to);
  List<AnalyticsSummary.EventTypeMetric> metrics=events.countByTypeBetween(from,to).stream()
    .map(r->new AnalyticsSummary.EventTypeMetric(r.getEventType(),r.getEventCount())).toList();
  return new AnalyticsSummary(from,to,total,metrics);
 }
 @Transactional(readOnly=true) public EducationalAnalyticsSummary educationalSummary(Instant from,Instant to){
  validateRange(from,to);
  return new EducationalAnalyticsSummary(from,to,
    count("enrollment.created",from,to),
    count("enrollment.completed",from,to),
    distinct("lesson.progress.recorded",from,to),
    count("lesson.progress.recorded",from,to),
    distinct("assessment.attempt.started",from,to),
    distinct("assessment.attempt.submitted",from,to));
 }
 private long count(String type,Instant from,Instant to){
  return events.countByEventTypeAndReceivedAtGreaterThanEqualAndReceivedAtLessThan(type,from,to);
 }
 private long distinct(String type,Instant from,Instant to){
  return events.countDistinctAggregateIdByEventTypeAndReceivedAtGreaterThanEqualAndReceivedAtLessThan(type,from,to);
 }
 private void validateRange(Instant from,Instant to){
  if(from==null||to==null||!from.isBefore(to))throw new IllegalArgumentException("The from instant must be before the to instant");
  if(to.isAfter(Instant.now().plusSeconds(60)))throw new IllegalArgumentException("The to instant cannot be in the future");
 }
}