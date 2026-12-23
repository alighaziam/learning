package io.prouzal.assessment.infrastructure.persistence.repository;
import io.prouzal.assessment.domain.model.AssessmentStatus;
import io.prouzal.assessment.infrastructure.persistence.entity.AssessmentEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Optional;
public interface AssessmentRepository extends JpaRepository<AssessmentEntity,String>,JpaSpecificationExecutor<AssessmentEntity>{
 Page<AssessmentEntity> findAllByCourseIdAndStatus(String courseId,AssessmentStatus status,Pageable pageable);
 @Lock(LockModeType.PESSIMISTIC_WRITE)
 @Query("select a from AssessmentEntity a where a.id = :id")
 Optional<AssessmentEntity> findByIdForUpdate(@Param("id") String id);
}
