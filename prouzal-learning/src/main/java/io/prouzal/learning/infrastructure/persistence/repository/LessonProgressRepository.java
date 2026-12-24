package io.prouzal.learning.infrastructure.persistence.repository;
import io.prouzal.learning.infrastructure.persistence.entity.LessonProgressEntity;
import io.prouzal.learning.infrastructure.persistence.entity.EnrollmentEntity;
import io.prouzal.learning.domain.model.EnrollmentStatus;
import java.time.Instant;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.Collection;
public interface LessonProgressRepository extends JpaRepository<LessonProgressEntity,String>{
 interface OfferingProgressActivity { String getOfferingId(); long getEnrollmentCount(); }
 @Query("select e.offeringId as offeringId, count(distinct p.enrollmentId) as enrollmentCount "
   + "from LessonProgressEntity p, EnrollmentEntity e "
   + "where p.enrollmentId = e.id and e.offeringId is not null and p.updatedAt >= :from and p.updatedAt < :to "
   + "and e.status <> :cancelled group by e.offeringId order by e.offeringId")
 List<OfferingProgressActivity> summarizeOfferingProgressActivity(@Param("from") Instant from, @Param("to") Instant to,
       @Param("cancelled") EnrollmentStatus cancelled);
 interface CourseProgressActivity {
  String getCourseId();
  long getEnrollmentCount();
 }
 @Query("select e.courseId as courseId, count(distinct p.enrollmentId) as enrollmentCount "
   + "from LessonProgressEntity p, EnrollmentEntity e "
   + "where p.enrollmentId = e.id and p.updatedAt >= :from and p.updatedAt < :to "
   + "and e.status <> :cancelled group by e.courseId order by e.courseId")
 List<CourseProgressActivity> summarizeCourseProgressActivity(@Param("from") Instant from,
       @Param("to") Instant to,@Param("cancelled") EnrollmentStatus cancelled);
Optional<LessonProgressEntity> findByEnrollmentIdAndLessonId(String enrollmentId,String lessonId);List<LessonProgressEntity> findAllByEnrollmentIdOrderByUpdatedAtDesc(String enrollmentId);long countByEnrollmentIdAndCompletedTrue(String enrollmentId);long countByEnrollmentIdAndLessonIdInAndCompletedTrue(String enrollmentId,Collection<String> lessonIds);}
