package io.prouzal.notification.infrastructure.persistence.specification;
import io.prouzal.notification.domain.model.NotificationStatus;
import io.prouzal.notification.infrastructure.persistence.entity.NotificationEntity;
import org.springframework.data.jpa.domain.Specification;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
public final class NotificationSpecifications{
 private NotificationSpecifications(){}
 public static Specification<NotificationEntity> forRecipient(String recipient,String query,NotificationStatus status){
  return (root,cq,cb)->{List<Predicate> p=new ArrayList<>();p.add(cb.equal(root.get("recipientSubject"),recipient));
   if(status!=null)p.add(cb.equal(root.get("status"),status));
   if(query!=null&&!query.isBlank()){String q=query.trim().toLowerCase().replace("\\","\\\\").replace("%","\\%").replace("_","\\_");
    p.add(cb.or(cb.like(cb.lower(root.get("templateKey")),"%"+q+"%",'\\'),cb.like(cb.lower(root.get("channel")),"%"+q+"%",'\\')));}
   return cb.and(p.toArray(Predicate[]::new));};
 }
}
