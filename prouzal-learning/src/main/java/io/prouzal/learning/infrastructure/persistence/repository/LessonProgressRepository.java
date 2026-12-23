package io.prouzal.learning.infrastructure.persistence.repository;
import io.prouzal.learning.infrastructure.persistence.entity.LessonProgressEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.Collection;
public interface LessonProgressRepository extends JpaRepository<LessonProgressEntity,String>{Optional<LessonProgressEntity> findByEnrollmentIdAndLessonId(String enrollmentId,String lessonId);List<LessonProgressEntity> findAllByEnrollmentIdOrderByUpdatedAtDesc(String enrollmentId);long countByEnrollmentIdAndCompletedTrue(String enrollmentId);long countByEnrollmentIdAndLessonIdInAndCompletedTrue(String enrollmentId,Collection<String> lessonIds);}
