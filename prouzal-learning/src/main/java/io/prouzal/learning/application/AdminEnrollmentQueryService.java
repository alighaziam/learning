package io.prouzal.learning.application;

import io.prouzal.learning.domain.model.EnrollmentStatus;
import io.prouzal.learning.infrastructure.persistence.entity.EnrollmentEntity;
import io.prouzal.learning.infrastructure.persistence.repository.EnrollmentRepository;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Locale;

@Service
@Transactional(readOnly = true)
public class AdminEnrollmentQueryService {
    private final EnrollmentRepository enrollments;

    public AdminEnrollmentQueryService(EnrollmentRepository enrollments) {
        this.enrollments = enrollments;
    }

    public Page<EnrollmentRow> search(int page, int size, EnrollmentStatus status, String query) {
        validatePage(page, size);
        return enrollments.findAll(filters(status, query),
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "enrolledAt").and(Sort.by("id"))))
                .map(value -> new EnrollmentRow(value.getId(), value.getLearnerSubject(), value.getCourseId(),
                        value.getStatus(), value.getEnrolledAt()));
    }

    private static Specification<EnrollmentEntity> filters(EnrollmentStatus status, String query) {
        return (root, criteria, builder) -> {
            var predicates = new ArrayList<Predicate>();
            if (status != null) predicates.add(builder.equal(root.get("status"), status));
            if (query != null && !query.isBlank()) {
                String term = escapedLike(query);
                predicates.add(builder.or(
                        builder.like(builder.lower(root.get("learnerSubject")), term, '\\'),
                        builder.like(builder.lower(root.get("courseId")), term, '\\')));
            }
            return builder.and(predicates.toArray(Predicate[]::new));
        };
    }

    private static String escapedLike(String query) {
        return "%" + query.trim().toLowerCase(Locale.ROOT).replace("\\", "\\\\")
                .replace("%", "\\%").replace("_", "\\_") + "%";
    }

    private static void validatePage(int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new IllegalArgumentException("page must be >= 0 and size between 1 and 100");
        }
    }

    public record EnrollmentRow(String id, String learnerSubject, String courseId,
                                EnrollmentStatus status, Instant enrolledAt) {}
}
