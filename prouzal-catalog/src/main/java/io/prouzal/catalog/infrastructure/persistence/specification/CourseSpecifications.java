package io.prouzal.catalog.infrastructure.persistence.specification;

import io.prouzal.catalog.domain.model.CourseStatus;
import io.prouzal.catalog.infrastructure.persistence.entity.CourseEntity;
import org.springframework.data.jpa.domain.Specification;

import java.util.Locale;

public final class CourseSpecifications {

    private CourseSpecifications() {
    }

    public static Specification<CourseEntity> matchingText(String query) {
        String term = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        if (term.isEmpty()) {
            return (root, criteriaQuery, criteriaBuilder) -> criteriaBuilder.conjunction();
        }
        String escaped = term.replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
        String pattern = "%" + escaped + "%";
        return (root, criteriaQuery, criteriaBuilder) -> criteriaBuilder.or(
                criteriaBuilder.like(criteriaBuilder.lower(root.get("title")), pattern, '\\'),
                criteriaBuilder.like(criteriaBuilder.lower(root.get("slug")), pattern, '\\')
        );
    }

    public static Specification<CourseEntity> hasStatus(CourseStatus status) {
        if (status == null) {
            return (root, criteriaQuery, criteriaBuilder) -> criteriaBuilder.conjunction();
        }
        return (root, criteriaQuery, criteriaBuilder) ->
                criteriaBuilder.equal(root.get("status"), status);
    }
}
