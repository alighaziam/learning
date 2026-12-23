package io.prouzal.analytics.infrastructure.persistence;

import io.prouzal.analytics.infrastructure.persistence.entity.AnalyticsEventEntity;
import io.prouzal.analytics.infrastructure.persistence.repository.AnalyticsEventRepository;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.test.context.ContextConfiguration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest(properties = {
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.datasource.url=jdbc:h2:mem:analytics;DB_CLOSE_DELAY=-1;MODE=Oracle",
        "spring.datasource.driver-class-name=org.h2.Driver"
})
@ContextConfiguration(classes = AnalyticsEventRepositoryIntegrationTest.JpaTestApplication.class)
class AnalyticsEventRepositoryIntegrationTest {

    @SpringBootConfiguration
    @EnableAutoConfiguration
    @EntityScan(basePackageClasses = AnalyticsEventEntity.class)
    @EnableJpaRepositories(basePackageClasses = AnalyticsEventRepository.class)
    static class JpaTestApplication {}

    @Autowired AnalyticsEventRepository events;
    @Autowired EntityManager entityManager;

    @Test
    void aggregatesEventTypesWithinHalfOpenTimeRange() {
        Instant from = Instant.parse("2026-01-01T00:00:00Z");
        Instant inside = from.plusSeconds(10);
        Instant to = from.plusSeconds(20);
        events.saveAndFlush(AnalyticsEventEntity.received(
                "event-1", "course.published", "Course", "course-1", inside));
        events.saveAndFlush(AnalyticsEventEntity.received(
                "event-2", "course.published", "Course", "course-2", inside));
        events.saveAndFlush(AnalyticsEventEntity.received(
                "event-3", "lesson.published", "Lesson", "lesson-1", to));

        assertThat(events.countByReceivedAtGreaterThanEqualAndReceivedAtLessThan(from, to)).isEqualTo(2);
        assertThat(events.countByTypeBetween(from, to)).singleElement().satisfies(row -> {
            assertThat(row.getEventType()).isEqualTo("course.published");
            assertThat(row.getEventCount()).isEqualTo(2);
        });
    }

    @Test
    void databaseRejectsDuplicateEventIds() {
        entityManager.persist(AnalyticsEventEntity.received(
                "same-event", "course.published", "Course", "course-1", Instant.now()));
        entityManager.flush();

        assertThatThrownBy(() -> {
            entityManager.persist(AnalyticsEventEntity.received(
                    "same-event", "course.published", "Course", "course-2", Instant.now()));
            entityManager.flush();
        }).isInstanceOf(RuntimeException.class);
    }
}
