package io.prouzal.content.infrastructure.persistence.specification;
import io.prouzal.content.domain.model.LessonStatus;
import io.prouzal.content.infrastructure.persistence.entity.LessonEntity;
import org.springframework.data.jpa.domain.Specification;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
public final class LessonSpecifications {
 private LessonSpecifications(){}
 public static Specification<LessonEntity> matching(String courseId,String q,LessonStatus status){return (root,query,cb)->{List<Predicate> p=new ArrayList<>();p.add(cb.equal(root.get("courseId"),courseId));if(status!=null)p.add(cb.equal(root.get("status"),status));if(q!=null&&!q.isBlank()){String s=q.trim().toLowerCase().replace("\\","\\\\").replace("%","\\%").replace("_","\\_");String like="%"+s+"%";p.add(cb.or(cb.like(cb.lower(root.get("title")),like,'\\'),cb.like(cb.lower(root.get("slug")),like,'\\')));}return cb.and(p.toArray(Predicate[]::new));};}
}