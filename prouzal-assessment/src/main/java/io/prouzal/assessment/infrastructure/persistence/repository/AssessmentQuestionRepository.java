package io.prouzal.assessment.infrastructure.persistence.repository;
import io.prouzal.assessment.infrastructure.persistence.entity.AssessmentQuestionEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
public interface AssessmentQuestionRepository extends JpaRepository<AssessmentQuestionEntity,String>{
 Page<AssessmentQuestionEntity> findAllByAssessmentId(String assessmentId,Pageable pageable);
 List<AssessmentQuestionEntity> findAllByAssessmentIdOrderByOrderAsc(String assessmentId);
 Optional<AssessmentQuestionEntity> findByIdAndAssessmentId(String id,String assessmentId);
 boolean existsByAssessmentIdAndOrder(String assessmentId,int order);
 boolean existsByAssessmentIdAndOrderAndIdNot(String assessmentId,int order,String id);
 long countByAssessmentId(String assessmentId);
}
