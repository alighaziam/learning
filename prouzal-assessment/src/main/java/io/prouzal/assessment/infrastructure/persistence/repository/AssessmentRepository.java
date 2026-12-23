package io.prouzal.assessment.infrastructure.persistence.repository;
import io.prouzal.assessment.domain.model.AssessmentStatus;
import io.prouzal.assessment.infrastructure.persistence.entity.AssessmentEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
public interface AssessmentRepository extends JpaRepository<AssessmentEntity,String>,JpaSpecificationExecutor<AssessmentEntity>{
 Page<AssessmentEntity> findAllByCourseIdAndStatus(String courseId,AssessmentStatus status,Pageable pageable);
}
