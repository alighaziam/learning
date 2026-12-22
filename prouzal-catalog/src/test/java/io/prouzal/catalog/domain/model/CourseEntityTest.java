package io.prouzal.catalog.domain.model;

import io.prouzal.catalog.infrastructure.persistence.entity.CourseEntity;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CourseEntityTest {

    private static final Instant NOW = Instant.parse("2026-12-22T10:00:00Z");

    @Test
    void newCourseStartsAsDraft() {
        CourseEntity course = new CourseEntity("Spring Boot", "spring-boot", null, NOW);

        assertEquals(CourseStatus.DRAFT, course.getStatus());
        assertEquals("spring-boot", course.getSlug());
    }

    @Test
    void archivedCourseCannotBeEditedOrReactivated() {
        CourseEntity course = new CourseEntity("Spring Boot", "spring-boot", null, NOW);
        course.changeStatus(CourseStatus.ARCHIVED, NOW);

        assertThrows(IllegalStateException.class,
                () -> course.update("Updated", "updated", null, NOW.plusSeconds(1)));
        assertThrows(IllegalStateException.class,
                () -> course.changeStatus(CourseStatus.PUBLISHED, NOW.plusSeconds(1)));
    }

    @Test
    void draftCanBePublished() {
        CourseEntity course = new CourseEntity("Spring Boot", "spring-boot", null, NOW);

        course.changeStatus(CourseStatus.PUBLISHED, NOW.plusSeconds(1));

        assertEquals(CourseStatus.PUBLISHED, course.getStatus());
    }
}
