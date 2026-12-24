package io.prouzal.assessment.infrastructure.persistence.repository;
import io.prouzal.assessment.domain.model.AttemptStatus;
import io.prouzal.assessment.infrastructure.persistence.entity.AssessmentAttemptEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import io.prouzal.assessment.infrastructure.persistence.entity.AssessmentEntity;
import java.util.List;
import java.util.Optional;
public interface AssessmentAttemptRepository extends JpaRepository<AssessmentAttemptEntity,String>{
 Optional<AssessmentAttemptEntity> findByIdAndLearnerSubject(String id,String learnerSubject);
 long countByLearnerSubjectAndAssessmentId(String learnerSubject,String assessmentId);
 Page<AssessmentAttemptEntity> findAllByLearnerSubject(String learnerSubject,Pageable pageable);
 List<AssessmentAttemptEntity> findAllByLearnerSubjectAndStatus(String learnerSubject, AttemptStatus status);
 @Query("select a from AssessmentAttemptEntity a, AssessmentEntity ass where a.assessmentId = ass.id and a.learnerSubject in :learners and a.status = :status and ass.courseId in :courses")
 List<AssessmentAttemptEntity> findTeacherGradeAttempts(@Param("learners") List<String> learnerSubjects,
                                                        @Param("status") AttemptStatus status,
                                                        @Param("courses") List<String> courseIds);
}
