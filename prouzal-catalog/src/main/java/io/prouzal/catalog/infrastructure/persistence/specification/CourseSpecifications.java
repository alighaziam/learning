package io.prouzal.catalog.infrastructure.persistence.specification;

import io.prouzal.catalog.domain.model.CourseStatus;
import io.prouzal.catalog.infrastructure.persistence.entity.CourseEntity;
import org.springframework.data.jpa.domain.Specification;

import java.util.Collection;
import java.util.Locale;

public final class CourseSpecifications {

    private CourseSpecifications() {
    }

    public static Specification<CourseEntity> matchingText(String query) {
        String term = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        if (term.isEmpty()) {
            return (root, criteriaQuery, criteriaBuilder) -> criteriaBuilder.conjunction();
        }
        String escaped = escapeLike(term);
        String pattern = "%" + escaped + "%";
        return (root, criteriaQuery, criteriaBuilder) -> criteriaBuilder.or(
                criteriaBuilder.like(criteriaBuilder.lower(root.get("title")), pattern, '\\'),
                criteriaBuilder.like(criteriaBuilder.lower(root.get("slug")), pattern, '\\')
        );
    }

    public static Specification<CourseEntity> withIdsAndTitle(Collection<String> ids, String query) {
        if (ids == null || ids.isEmpty()) {
            return (root, criteriaQuery, criteriaBuilder) -> criteriaBuilder.disjunction();
        }
        String term = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        return (root, criteriaQuery, criteriaBuilder) -> {
            var idPredicate = root.get("id").in(ids);
            if (term.isEmpty()) {
                return idPredicate;
            }
            return criteriaBuilder.and(idPredicate,
                    criteriaBuilder.like(criteriaBuilder.lower(root.get("title")),
                            "%" + escapeLike(term) + "%", '\\'));
        };
    }

    public static Specification<CourseEntity> hasStatus(CourseStatus status) {
        if (status == null) {
            return (root, criteriaQuery, criteriaBuilder) -> criteriaBuilder.conjunction();
        }
        return (root, criteriaQuery, criteriaBuilder) ->
                criteriaBuilder.equal(root.get("status"), status);
    }

    private static String escapeLike(String value) {
        return value.replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }
}
