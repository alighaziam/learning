package io.prouzal.assessment.infrastructure.persistence.repository;
import io.prouzal.assessment.domain.model.AttemptStatus;
import io.prouzal.assessment.infrastructure.persistence.entity.AssessmentAttemptEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
public interface AssessmentAttemptRepository extends JpaRepository<AssessmentAttemptEntity,String>{
 Optional<AssessmentAttemptEntity> findByIdAndLearnerSubject(String id,String learnerSubject);
 long countByLearnerSubjectAndAssessmentId(String learnerSubject,String assessmentId);
 Page<AssessmentAttemptEntity> findAllByLearnerSubject(String learnerSubject,Pageable pageable);
 List<AssessmentAttemptEntity> findAllByLearnerSubjectAndStatus(String learnerSubject, AttemptStatus status);
 List<AssessmentAttemptEntity> findAllByLearnerSubjectInAndStatus(List<String> learnerSubjects, AttemptStatus status);
}
