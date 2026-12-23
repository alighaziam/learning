package io.prouzal.learning.infrastructure.persistence.specification;
import io.prouzal.learning.domain.model.EnrollmentStatus;
import io.prouzal.learning.infrastructure.persistence.entity.EnrollmentEntity;
import org.springframework.data.jpa.domain.Specification;
public final class EnrollmentSpecifications {
 private EnrollmentSpecifications() {}
 public static Specification<EnrollmentEntity> forLearner(String subject){return (root,query,cb)->cb.equal(root.get("learnerSubject"),subject);}
 public static Specification<EnrollmentEntity> hasStatus(EnrollmentStatus status){return (root,query,cb)->status==null?cb.conjunction():cb.equal(root.get("status"),status);}
 public static Specification<EnrollmentEntity> matchingText(String text){return (root,query,cb)->{if(text==null||text.isBlank())return cb.conjunction();String value=text.trim().toLowerCase().replace("\\","\\\\").replace("%","\\%").replace("_","\\_");return cb.like(cb.lower(root.get("courseId")), "%"+value+"%", '\\');};}
}
