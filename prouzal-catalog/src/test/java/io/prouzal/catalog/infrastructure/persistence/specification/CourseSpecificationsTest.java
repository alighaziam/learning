package io.prouzal.catalog.infrastructure.persistence.specification;

import io.prouzal.catalog.domain.model.CourseStatus;
import io.prouzal.catalog.infrastructure.persistence.entity.CourseEntity;
import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.domain.Specification;

import static org.junit.jupiter.api.Assertions.assertNotNull;

class CourseSpecificationsTest {

    @Test
    void createsTextAndStatusSpecificationsThatCanBeComposed() {
        Specification<CourseEntity> specification = CourseSpecifications.matchingText(" Spring_% ")
                .and(CourseSpecifications.hasStatus(CourseStatus.DRAFT));

        assertNotNull(specification);
    }

    @Test
    void acceptsEmptySearchAndNullStatusAsNoOpFilters() {
        Specification<CourseEntity> specification = CourseSpecifications.matchingText(" ")
                .and(CourseSpecifications.hasStatus(null));

        assertNotNull(specification);
    }
}
