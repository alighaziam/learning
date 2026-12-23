package io.prouzal.assessment.infrastructure.persistence.repository;
import io.prouzal.assessment.infrastructure.persistence.entity.AssessmentOptionEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;
public interface AssessmentOptionRepository extends JpaRepository<AssessmentOptionEntity,String>{
 List<AssessmentOptionEntity> findAllByQuestionIdOrderByOrderAsc(String questionId);
 List<AssessmentOptionEntity> findAllByQuestionIdInOrderByQuestionIdAscOrderAsc(Collection<String> questionIds);
 void deleteAllByQuestionId(String questionId);
}
