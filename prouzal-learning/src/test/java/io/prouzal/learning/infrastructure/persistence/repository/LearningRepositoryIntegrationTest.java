package io.prouzal.learning.infrastructure.persistence.repository;

import io.prouzal.learning.domain.model.EnrollmentStatus;
import io.prouzal.learning.infrastructure.persistence.entity.EnrollmentEntity;
import io.prouzal.learning.infrastructure.persistence.entity.LessonProgressEntity;
import io.prouzal.learning.infrastructure.persistence.repository.EnrollmentRepository;
import io.prouzal.learning.infrastructure.persistence.repository.LessonProgressRepository;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

import io.prouzal.learning.infrastructure.persistence.specification.EnrollmentSpecifications;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:learning-integration;DB_CLOSE_DELAY=-1;MODE=Oracle",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.hibernate.ddl-auto=create-drop"
    @Test
    void treatsSearchWildcardsAsLiteralCharacters() {
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        enrollments.save(new EnrollmentEntity("learner-a", "course_alpha", now));
        enrollments.save(new EnrollmentEntity("learner-a", "courseXalpha", now.plusSeconds(1)));

        var result = enrollments.findAll(
                EnrollmentSpecifications.forLearner("learner-a")
                        .and(EnrollmentSpecifications.matchingText("course_")),
                PageRequest.of(0, 10)
        );

        assertThat(result.getContent()).hasSize(1);
        assertThat(result.getContent().getFirst().getCourseId()).isEqualTo("course_alpha");
    }
})
class LearningRepositoryIntegrationTest {

    @SpringBootConfiguration
    @EnableAutoConfiguration
    @EntityScan(basePackageClasses = EnrollmentEntity.class)
    @EnableJpaRepositories(basePackageClasses = EnrollmentRepository.class)
    static class TestApplication {
    }


    @Autowired
    private EnrollmentRepository enrollments;

    @Autowired
    private LessonProgressRepository progress;

    @BeforeEach
    void cleanDatabase() {
        progress.deleteAll();
        enrollments.deleteAll();
    }

    @Test
    void filtersByLearnerAndStatusAndPaginatesWithStableSort() {
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        enrollments.save(new EnrollmentEntity("learner-a", "course-alpha", now));
        enrollments.save(new EnrollmentEntity("learner-a", "course-beta", now.plusSeconds(1)));
        enrollments.save(new EnrollmentEntity("learner-b", "course-gamma", now.plusSeconds(2)));

        var spec = EnrollmentSpecifications.forLearner("learner-a")
                .and(EnrollmentSpecifications.hasStatus(EnrollmentStatus.ACTIVE))
                .and(EnrollmentSpecifications.matchingText("COURSE-"));

        var firstPage = enrollments.findAll(
                spec,
                PageRequest.of(0, 1, Sort.by("courseId").ascending().and(Sort.by("id").ascending()))
        );
        var secondPage = enrollments.findAll(
                spec,
                PageRequest.of(1, 1, Sort.by("courseId").ascending().and(Sort.by("id").ascending()))
        );

        assertThat(firstPage.getTotalElements()).isEqualTo(2);
        assertThat(firstPage.getTotalPages()).isEqualTo(2);
        assertThat(firstPage.getContent()).hasSize(1);
        assertThat(secondPage.getContent()).hasSize(1);
        assertThat(firstPage.getContent().getFirst().getCourseId()).isEqualTo("course-alpha");
        assertThat(secondPage.getContent().getFirst().getCourseId()).isEqualTo("course-beta");
    }

    @Test
    void persistsAndReadsLessonProgressForEnrollment() {
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        var enrollment = enrollments.save(new EnrollmentEntity("learner-a", "course-alpha", now));
        progress.save(new LessonProgressEntity(enrollment.getId(), "lesson-1", 125, true, now));

        var rows = progress.findAllByEnrollmentIdOrderByUpdatedAtDesc(enrollment.getId());

        assertThat(rows).hasSize(1);
        assertThat(rows.getFirst().getLessonId()).isEqualTo("lesson-1");
        assertThat(rows.getFirst().isCompleted()).isTrue();
        assertThat(progress.countByEnrollmentIdAndCompletedTrue(enrollment.getId())).isEqualTo(1);
    }
}
