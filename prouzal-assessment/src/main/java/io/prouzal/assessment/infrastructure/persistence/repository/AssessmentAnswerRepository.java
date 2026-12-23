package io.prouzal.assessment.infrastructure.persistence.repository;
import io.prouzal.assessment.infrastructure.persistence.entity.AssessmentAnswerEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
public interface AssessmentAnswerRepository extends JpaRepository<AssessmentAnswerEntity,String>{
 Optional<AssessmentAnswerEntity> findByAttemptIdAndQuestionId(String attemptId,String questionId);
 List<AssessmentAnswerEntity> findAllByAttemptId(String attemptId);
}
