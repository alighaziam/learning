package io.prouzal.learning.infrastructure.persistence.repository;

import io.prouzal.learning.domain.model.EnrollmentStatus;
import io.prouzal.learning.infrastructure.persistence.entity.EnrollmentEntity;
import io.prouzal.learning.infrastructure.persistence.entity.LessonProgressEntity;
import io.prouzal.learning.infrastructure.persistence.entity.MathGameSessionEntity;
import io.prouzal.learning.infrastructure.persistence.specification.EnrollmentSpecifications;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:learning-integration;DB_CLOSE_DELAY=-1;MODE=Oracle",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.hibernate.ddl-auto=create-drop"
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

    @Autowired
    private MathGameSessionRepository gameSessions;

    @BeforeEach
    void cleanDatabase() {
        gameSessions.deleteAll();
        progress.deleteAll();
        enrollments.deleteAll();
    }

    @Test
    void reactivatedEnrollmentRetainsPersistedProgress() {
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        var enrollment = enrollments.save(new EnrollmentEntity("learner-reactivate", "course-reactivate", now));
        progress.save(new LessonProgressEntity(enrollment.getId(), "lesson-1", 125, true, now));
        enrollment.cancel(now.plusSeconds(1));
        enrollments.saveAndFlush(enrollment);
        enrollment.reactivate(now.plusSeconds(2));
        enrollments.saveAndFlush(enrollment);

        var stored = enrollments.findByLearnerSubjectAndCourseIdAndOfferingIdIsNull("learner-reactivate", "course-reactivate").orElseThrow();
        assertThat(stored.getStatus()).isEqualTo(EnrollmentStatus.ACTIVE);
        assertThat(progress.findAllByEnrollmentIdOrderByUpdatedAtDesc(stored.getId()))
                .singleElement().satisfies(item -> assertThat(item.isCompleted()).isTrue());
    }


    @Test
    void keepsLegacyAndClassOfferingEnrollmentsAsSeparateRecords() {
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        String offeringId = "f4f4f4f4-1111-4111-8111-f4f4f4f4f4f4";
        var legacy = enrollments.save(new EnrollmentEntity("learner-multi", "course-multi", now));
        var classroom = enrollments.save(new EnrollmentEntity("learner-multi", "course-multi", offeringId, now.plusSeconds(1)));
        enrollments.flush();

        assertThat(enrollments.findByLearnerSubjectAndCourseIdAndOfferingIdIsNull("learner-multi", "course-multi"))
                .get().satisfies(stored -> assertThat(stored.getId()).isEqualTo(legacy.getId()));
        assertThat(enrollments.findByLearnerSubjectAndCourseIdAndOfferingId("learner-multi", "course-multi", offeringId))
                .get().satisfies(stored -> assertThat(stored.getId()).isEqualTo(classroom.getId()));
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

    @Test
    void countsOnlyCompletedLessonsInThePublishedCurriculum() {
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        var enrollment = enrollments.save(new EnrollmentEntity("learner-a", "course-alpha", now));
        progress.save(new LessonProgressEntity(enrollment.getId(), "published-1", 10, true, now));
        progress.save(new LessonProgressEntity(enrollment.getId(), "published-2", 20, true, now));
        progress.save(new LessonProgressEntity(enrollment.getId(), "archived-lesson", 30, true, now));
        assertThat(progress.countByEnrollmentIdAndLessonIdInAndCompletedTrue(
                enrollment.getId(), List.of("published-1", "published-2"))).isEqualTo(2);
        assertThat(progress.countByEnrollmentIdAndLessonIdInAndCompletedTrue(
                enrollment.getId(), List.of("published-2"))).isEqualTo(1);
    }

    @Test
    void aggregatesCourseEnrollmentStatusAndInitialEnrollmentDateWithoutLearnerIdentifiers() {
        Instant from = Instant.parse("2026-01-10T00:00:00Z");
        Instant to = Instant.parse("2026-01-20T00:00:00Z");
        var active = enrollments.save(new EnrollmentEntity("learner-a", "course-alpha",
                Instant.parse("2026-01-12T00:00:00Z")));
        var completed = new EnrollmentEntity("learner-b", "course-alpha",
                Instant.parse("2026-01-05T00:00:00Z"));
        completed.complete(Instant.parse("2026-01-18T00:00:00Z"));
        enrollments.save(completed);
        var cancelled = new EnrollmentEntity("learner-c", "course-alpha",
                Instant.parse("2026-01-14T00:00:00Z"));
        cancelled.cancel(Instant.parse("2026-01-15T00:00:00Z"));
        enrollments.save(cancelled);
        enrollments.save(new EnrollmentEntity("learner-d", "course-beta",
                Instant.parse("2026-01-13T00:00:00Z")));

        var rows = enrollments.summarizeCourseEnrollmentStatus(from, to);

        assertThat(rows).filteredOn(row -> row.getCourseId().equals("course-alpha")).hasSize(3);
        assertThat(rows).filteredOn(row -> row.getCourseId().equals("course-alpha"))
                .filteredOn(row -> row.getStatus() == EnrollmentStatus.ACTIVE)
                .singleElement().satisfies(row -> {
                    assertThat(row.getEnrollmentCount()).isEqualTo(1);
                    assertThat(row.getNewEnrollmentCount()).isEqualTo(1);
                });
        assertThat(rows).filteredOn(row -> row.getCourseId().equals("course-alpha"))
                .filteredOn(row -> row.getStatus() == EnrollmentStatus.COMPLETED)
                .singleElement().satisfies(row -> {
                    assertThat(row.getEnrollmentCount()).isEqualTo(1);
                    assertThat(row.getNewEnrollmentCount()).isZero();
                });
        assertThat(rows).filteredOn(row -> row.getCourseId().equals("course-alpha"))
                .filteredOn(row -> row.getStatus() == EnrollmentStatus.CANCELLED)
                .singleElement().satisfies(row -> {
                    assertThat(row.getEnrollmentCount()).isEqualTo(1);
                    assertThat(row.getNewEnrollmentCount()).isEqualTo(1);
                });
    }

    @Test
    void aggregatesDistinctEnrollmentsWithProgressUpdatedDuringInterval() {
        Instant from = Instant.parse("2026-01-10T00:00:00Z");
        Instant to = Instant.parse("2026-01-20T00:00:00Z");
        var first = enrollments.save(new EnrollmentEntity("learner-a", "course-alpha", from));
        var second = enrollments.save(new EnrollmentEntity("learner-b", "course-alpha", from));
        var cancelled = new EnrollmentEntity("learner-c", "course-alpha", from);
        cancelled.cancel(from.plusSeconds(1));
        enrollments.save(cancelled);
        progress.save(new LessonProgressEntity(first.getId(), "lesson-1", 10, false, from.plusSeconds(5)));
        progress.save(new LessonProgressEntity(first.getId(), "lesson-2", 20, true, from.plusSeconds(10)));
        progress.save(new LessonProgressEntity(second.getId(), "lesson-1", 30, true, from.plusSeconds(15)));
        progress.save(new LessonProgressEntity(cancelled.getId(), "lesson-1", 40, true, from.plusSeconds(20)));

        var rows = progress.summarizeCourseProgressActivity(from, to, EnrollmentStatus.CANCELLED);

        assertThat(rows).singleElement().satisfies(row -> {
            assertThat(row.getCourseId()).isEqualTo("course-alpha");
            assertThat(row.getEnrollmentCount()).isEqualTo(2);
        });
    }

    @Test
    void persistsMathGameSessionsAndScopesHistoryToTheCurrentLearner() {
        Instant now = Instant.parse("2026-01-20T00:00:00Z");
        gameSessions.save(new MathGameSessionEntity("learner-a", 3, 8, 95, now));
        gameSessions.save(new MathGameSessionEntity("learner-a", 4, 10, 80, now.plusSeconds(10)));
        gameSessions.save(new MathGameSessionEntity("learner-b", 2, 6, 120, now.plusSeconds(20)));

        var page = gameSessions.findAllByLearnerSubject("learner-a",
                PageRequest.of(0, 1, Sort.by(Sort.Direction.DESC, "completedAt")
                        .and(Sort.by(Sort.Direction.DESC, "id"))));

        assertThat(page.getTotalElements()).isEqualTo(2);
        assertThat(page.getContent()).singleElement().satisfies(session -> {
            assertThat(session.getLearnerSubject()).isEqualTo("learner-a");
            assertThat(session.getGrade()).isEqualTo(4);
            assertThat(session.getScore()).isEqualTo(10);
            assertThat(session.getDurationSeconds()).isEqualTo(80);
        });
    }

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
}
