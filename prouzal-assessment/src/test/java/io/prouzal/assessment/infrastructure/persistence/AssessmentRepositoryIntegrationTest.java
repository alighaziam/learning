package io.prouzal.assessment.infrastructure.persistence;

import io.prouzal.assessment.domain.model.AssessmentStatus;
import io.prouzal.assessment.infrastructure.persistence.entity.AssessmentAnswerEntity;
import io.prouzal.assessment.infrastructure.persistence.entity.AssessmentAttemptEntity;
import io.prouzal.assessment.infrastructure.persistence.entity.AssessmentEntity;
import io.prouzal.assessment.infrastructure.persistence.repository.AssessmentAnswerRepository;
import io.prouzal.assessment.infrastructure.persistence.repository.AssessmentAttemptRepository;
import io.prouzal.assessment.infrastructure.persistence.repository.AssessmentRepository;
import io.prouzal.assessment.infrastructure.persistence.specification.AssessmentSpecifications;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.test.context.ContextConfiguration;
import java.time.Instant;
import java.util.Set;
import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest(properties={"spring.jpa.hibernate.ddl-auto=create-drop","spring.datasource.url=jdbc:h2:mem:assessment;DB_CLOSE_DELAY=-1;MODE=Oracle","spring.datasource.driver-class-name=org.h2.Driver"})
@ContextConfiguration(classes=AssessmentRepositoryIntegrationTest.JpaTestApplication.class)
class AssessmentRepositoryIntegrationTest {
 @SpringBootConfiguration @EnableAutoConfiguration
 @EntityScan(basePackageClasses=AssessmentEntity.class)
 @EnableJpaRepositories(basePackageClasses=AssessmentRepository.class)
 static class JpaTestApplication {}
 @Autowired AssessmentRepository assessments;
 @Autowired AssessmentAttemptRepository attempts;
 @Autowired AssessmentAnswerRepository answers;
 private static final Instant NOW=Instant.parse("2026-01-01T00:00:00Z");

 @Test void searchesByTextAndStatusAndUsesStableDatabasePagination(){
  var a=new AssessmentEntity("course-a","Java Basics","intro",70,2,NOW);a.publish(NOW.plusSeconds(1));
  var b=new AssessmentEntity("course-a","Java Advanced","deep dive",80,1,NOW);
  var c=new AssessmentEntity("course-b","Python Basics","intro",60,0,NOW);c.publish(NOW.plusSeconds(2));
  assessments.saveAllAndFlush(java.util.List.of(a,b,c));
  var spec=AssessmentSpecifications.matching("JAVA").and(AssessmentSpecifications.hasStatus(AssessmentStatus.PUBLISHED));
  var page=assessments.findAll(spec,PageRequest.of(0,1,Sort.by("title").and(Sort.by("id"))));
  assertThat(page.getTotalElements()).isEqualTo(1);
  assertThat(page.getContent()).extracting(AssessmentEntity::getTitle).containsExactly("Java Basics");
 }
 @Test void escapesLikeWildcardsAsLiteralSearchCharacters(){
  assessments.saveAndFlush(new AssessmentEntity("course-a","100%_ Java",null,50,0,NOW));
  assessments.saveAndFlush(new AssessmentEntity("course-a","100XX Java",null,50,0,NOW));
  var result=assessments.findAll(AssessmentSpecifications.matching("%_"),PageRequest.of(0,10));
  assertThat(result).hasSize(1);
  assertThat(result.getContent().getFirst().getTitle()).isEqualTo("100%_ Java");
 }
 @Test void persistsSelectedOptionIdsForAttemptAnswers(){
  var assessment=assessments.saveAndFlush(new AssessmentEntity("course-a","Java Basics",null,70,2,NOW));
  var attempt=attempts.saveAndFlush(new AssessmentAttemptEntity(assessment.getId(),"learner-subject",NOW));
  answers.saveAndFlush(new AssessmentAnswerEntity(attempt.getId(),"question-1",Set.of("option-a","option-b"),NOW));
  var answer=answers.findByAttemptIdAndQuestionId(attempt.getId(),"question-1").orElseThrow();
  assertThat(answer.getSelectedOptionIds()).containsExactlyInAnyOrder("option-a","option-b");
 }
}
