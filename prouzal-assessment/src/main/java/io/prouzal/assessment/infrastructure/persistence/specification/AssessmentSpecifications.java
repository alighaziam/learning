package io.prouzal.assessment.infrastructure.persistence.specification;
import io.prouzal.assessment.domain.model.AssessmentStatus;
import io.prouzal.assessment.infrastructure.persistence.entity.AssessmentEntity;
import org.springframework.data.jpa.domain.Specification;
public final class AssessmentSpecifications {
 private AssessmentSpecifications(){}
 public static Specification<AssessmentEntity> matching(String q){return (root,query,cb)->{if(q==null||q.isBlank())return cb.conjunction();String v="%"+escape(q.trim().toLowerCase())+"%";return cb.or(cb.like(cb.lower(root.get("title")),v,'\\'),cb.like(cb.lower(root.get("description")),v,'\\'),cb.like(cb.lower(root.get("courseId")),v,'\\'));};}
 public static Specification<AssessmentEntity> hasStatus(AssessmentStatus status){return (root,query,cb)->status==null?cb.conjunction():cb.equal(root.get("status"),status);}
 private static String escape(String v){return v.replace("\\","\\\\").replace("%","\\%").replace("_","\\_");}
}
