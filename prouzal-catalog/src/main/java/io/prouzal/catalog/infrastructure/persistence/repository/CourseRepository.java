package io.prouzal.catalog.infrastructure.persistence.repository;

import io.prouzal.catalog.infrastructure.persistence.entity.CourseEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface CourseRepository extends JpaRepository<CourseEntity, String>,
        JpaSpecificationExecutor<CourseEntity> {
    boolean existsBySlug(String slug);
    boolean existsBySlugAndIdNot(String slug, String id);
}
