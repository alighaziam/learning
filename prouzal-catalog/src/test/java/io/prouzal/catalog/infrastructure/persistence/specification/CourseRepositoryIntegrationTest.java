package io.prouzal.catalog.infrastructure.persistence.specification;

import io.prouzal.catalog.domain.model.CourseStatus;
import io.prouzal.catalog.infrastructure.persistence.entity.CourseEntity;
import io.prouzal.catalog.infrastructure.persistence.repository.CourseRepository;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.ContextConfiguration;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest(properties = {
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.datasource.url=jdbc:h2:mem:catalog;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver"
})
@ContextConfiguration(classes = CourseRepositoryIntegrationTest.JpaTestApplication.class)
class CourseRepositoryIntegrationTest {

    private final CourseRepository repository;

    @Autowired
    CourseRepositoryIntegrationTest(CourseRepository repository) {
        this.repository = repository;
    }

    @Test
    void searchesTitleAndSlugCaseInsensitivelyAndCombinesStatusFilter() {
        save("Spring Boot Fundamentals", "spring-boot", CourseStatus.DRAFT);
        save("Advanced Java", "advanced-java", CourseStatus.PUBLISHED);
        save("Database Design", "spring-database", CourseStatus.PUBLISHED);

        var matchingText = repository.findAll(CourseSpecifications.matchingText("  SPRING  "));
        var matchingPublished = repository.findAll(
                CourseSpecifications.matchingText("spring")
                        .and(CourseSpecifications.hasStatus(CourseStatus.PUBLISHED)));

        assertThat(matchingText).hasSize(2);
        assertThat(matchingPublished)
                .extracting(CourseEntity::getSlug)
                .containsExactly("spring-database");
    }

    @Test
    void escapesLikeWildcardsInsteadOfTreatingThemAsSearchOperators() {
        save("100%_safe course", "safe-course", CourseStatus.DRAFT);
        save("Unrelated course", "unrelated", CourseStatus.DRAFT);

        var result = repository.findAll(CourseSpecifications.matchingText("%_"));

        assertThat(result)
                .extracting(CourseEntity::getSlug)
                .containsExactly("safe-course");
    }

    @Test
    void appliesDatabasePaginationAndStableRequestedSorting() {
        save("Zulu", "zulu", CourseStatus.DRAFT);
        save("Alpha", "alpha", CourseStatus.DRAFT);
        save("Mike", "mike", CourseStatus.PUBLISHED);

        Page<CourseEntity> firstPage = repository.findAll(
                CourseSpecifications.matchingText(null),
                PageRequest.of(0, 2, Sort.by("title").and(Sort.by("id"))));
        Page<CourseEntity> secondPage = repository.findAll(
                CourseSpecifications.matchingText(""),
                PageRequest.of(1, 2, Sort.by("title").and(Sort.by("id"))));

        assertThat(firstPage.getTotalElements()).isEqualTo(3);
        assertThat(firstPage.getTotalPages()).isEqualTo(2);
        assertThat(firstPage.getContent())
                .extracting(CourseEntity::getTitle)
                .containsExactly("Alpha", "Mike");
        assertThat(secondPage.getContent())
                .extracting(CourseEntity::getTitle)
                .containsExactly("Zulu");
    }

    private void save(String title, String slug, CourseStatus status) {
        CourseEntity course = new CourseEntity(title, slug, null, Instant.parse("2026-01-01T00:00:00Z"));
        if (status != CourseStatus.DRAFT) {
            course.changeStatus(status, Instant.parse("2026-01-02T00:00:00Z"));
        }
        repository.saveAndFlush(course);
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration
    @EntityScan(basePackageClasses = CourseEntity.class)
    @EnableJpaRepositories(basePackageClasses = CourseRepository.class)
    static class JpaTestApplication {
    }
}
