package io.prouzal.app.messaging;
import io.prouzal.kernel.outbox.*;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;
@Component
public class OutboxPublisher{
 private final OutboxEventRepository repository;private final RabbitTemplate rabbit;
 @Value("${prouzal.messaging.exchange:prouzal.events}") private String exchange;
 public OutboxPublisher(OutboxEventRepository repository,RabbitTemplate rabbit){this.repository=repository;this.rabbit=rabbit;}
 @Scheduled(fixedDelayString="${prouzal.messaging.outbox-poll-ms:1000}")
 @Transactional
 public void publishBatch(){
  var events=repository.lockPending(Instant.now(),PageRequest.of(0,50));
  for(var event:events){try{
   rabbit.convertAndSend(exchange,event.getEventType(),event.getPayload(),m->{m.getMessageProperties().setMessageId(event.getId());m.getMessageProperties().setHeader("eventType",event.getEventType());m.getMessageProperties().setHeader("aggregateType",event.getAggregateType());m.getMessageProperties().setHeader("aggregateId",event.getAggregateId());return m;});
   event.markPublished(Instant.now());
  }catch(Exception ex){long delaySeconds=Math.min(3600L,1L << Math.min(event.getAttempts(),11));event.recordFailure(ex.getMessage(),Instant.now().plusSeconds(delaySeconds));}}
 }
}
