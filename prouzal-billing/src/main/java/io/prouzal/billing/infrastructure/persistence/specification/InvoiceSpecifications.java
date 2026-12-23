package io.prouzal.billing.infrastructure.persistence.specification;
import io.prouzal.billing.domain.model.InvoiceStatus;
import io.prouzal.billing.infrastructure.persistence.entity.InvoiceEntity;
import org.springframework.data.jpa.domain.Specification;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
public final class InvoiceSpecifications {
 private InvoiceSpecifications(){}
 public static Specification<InvoiceEntity> matching(String learner,String query,InvoiceStatus status){
  return (root,cq,cb)->{List<Predicate> p=new ArrayList<>();p.add(cb.equal(root.get("learnerSubject"),learner));
   if(status!=null)p.add(cb.equal(root.get("status"),status));
   if(query!=null&&!query.isBlank()){String q=query.trim().toLowerCase().replace("\\","\\\\").replace("%","\\%").replace("_","\\_");
    p.add(cb.or(cb.like(cb.lower(root.get("invoiceNumber")),"%"+q+"%",'\\'),cb.like(cb.lower(root.get("description")),"%"+q+"%",'\\'),cb.like(cb.lower(root.get("courseId")),"%"+q+"%",'\\')));}
   return cb.and(p.toArray(Predicate[]::new));};
 }
}
