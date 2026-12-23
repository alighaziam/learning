package io.prouzal.kernel.outbox;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;
@Service
public class OutboxService{
 private final OutboxEventRepository repository;
 public OutboxService(OutboxEventRepository repository){this.repository=repository;}
 @Transactional public void append(String aggregateType,String aggregateId,String eventType,String payload){
  repository.save(OutboxEventEntity.pending(aggregateType,aggregateId,eventType,payload,Instant.now()));
 }
}
