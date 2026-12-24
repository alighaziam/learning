package io.prouzal.content.infrastructure.persistence.repository;

import io.prouzal.content.domain.model.LessonStatus;
import io.prouzal.content.infrastructure.persistence.entity.LessonEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface LessonRepository extends JpaRepository<LessonEntity, String>, JpaSpecificationExecutor<LessonEntity> {
    boolean existsByCourseIdAndSlug(String courseId, String slug);
    boolean existsByCourseIdAndSlugAndIdNot(String courseId, String slug, String id);
    boolean existsByCourseIdAndOrder(String courseId, int order);
    boolean existsByCourseIdAndOrderAndIdNot(String courseId, int order, String id);
    Optional<LessonEntity> findByIdAndCourseId(String id, String courseId);
    List<LessonEntity> findAllByCourseIdAndStatusOrderByOrderAsc(String courseId, LessonStatus status);
    List<LessonEntity> findAllByCourseIdInAndStatusOrderByCourseIdAscOrderAsc(
            Collection<String> courseIds, LessonStatus status);
    boolean existsByCourseIdAndStatus(String courseId, LessonStatus status);
    long countByCourseIdAndStatus(String courseId, LessonStatus status);
}
