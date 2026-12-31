package io.prouzal.learning.infrastructure.persistence.repository;
import io.prouzal.learning.infrastructure.persistence.entity.EnrollmentEntity;
import io.prouzal.learning.domain.model.EnrollmentStatus;
import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import java.util.Optional;
public interface EnrollmentRepository extends JpaRepository<EnrollmentEntity,String>,JpaSpecificationExecutor<EnrollmentEntity>{
 interface OfferingStatusCount { String getOfferingId(); EnrollmentStatus getStatus(); long getEnrollmentCount(); }
 @Query("select e.offeringId as offeringId, e.status as status, count(e) as enrollmentCount "
   + "from EnrollmentEntity e where e.offeringId is not null group by e.offeringId, e.status order by e.offeringId, e.status")
 List<OfferingStatusCount> summarizeOfferingEnrollmentStatus();
 interface CourseStatusCount {
  String getCourseId();
  EnrollmentStatus getStatus();
  long getEnrollmentCount();
  long getNewEnrollmentCount();
 }
 @Query("select e.courseId as courseId, e.status as status, count(e) as enrollmentCount, "
   + "sum(case when e.enrolledAt >= :from and e.enrolledAt < :to then 1 else 0 end) as newEnrollmentCount "
   + "from EnrollmentEntity e group by e.courseId, e.status order by e.courseId, e.status")
 List<CourseStatusCount> summarizeCourseEnrollmentStatus(@Param("from") Instant from,@Param("to") Instant to);
Optional<EnrollmentEntity> findByLearnerSubjectAndCourseIdAndOfferingId(String learnerSubject,String courseId,String offeringId);
Optional<EnrollmentEntity> findByLearnerSubjectAndCourseIdAndOfferingIdIsNull(String learnerSubject,String courseId);
boolean existsByLearnerSubjectAndCourseIdAndStatusNot(String learnerSubject,String courseId,EnrollmentStatus status);
boolean existsByLearnerSubjectAndCourseIdAndOfferingIdAndStatusNot(String learnerSubject,String courseId,String offeringId,EnrollmentStatus status);
List<EnrollmentEntity> findAllByLearnerSubjectAndCourseIdAndStatusNotAndOfferingIdIsNotNull(String learnerSubject,String courseId,EnrollmentStatus status);
Optional<EnrollmentEntity> findByIdAndLearnerSubject(String id,String learnerSubject);
@Lock(LockModeType.PESSIMISTIC_WRITE)
@Query("select e from EnrollmentEntity e where e.id = :id and e.learnerSubject = :learnerSubject")
Optional<EnrollmentEntity> findWithLockByIdAndLearnerSubject(@Param("id") String id,
                                                               @Param("learnerSubject") String learnerSubject);org.springframework.data.domain.Page<EnrollmentEntity> findByLearnerSubject(String learnerSubject,org.springframework.data.domain.Pageable pageable);}
