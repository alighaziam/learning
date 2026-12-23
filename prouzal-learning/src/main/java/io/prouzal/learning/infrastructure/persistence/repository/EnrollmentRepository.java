package io.prouzal.learning.infrastructure.persistence.repository;
import io.prouzal.learning.infrastructure.persistence.entity.EnrollmentEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import java.util.Optional;
public interface EnrollmentRepository extends JpaRepository<EnrollmentEntity,String>,JpaSpecificationExecutor<EnrollmentEntity>{Optional<EnrollmentEntity> findByLearnerSubjectAndCourseId(String learnerSubject,String courseId);Optional<EnrollmentEntity> findByIdAndLearnerSubject(String id,String learnerSubject);org.springframework.data.domain.Page<EnrollmentEntity> findByLearnerSubject(String learnerSubject,org.springframework.data.domain.Pageable pageable);}
