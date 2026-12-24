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
 @Test void aggregatesBestSubmittedAttemptPerLearnerAndAssessmentWithoutReturningIdentity(){
  Instant from=NOW.minusSeconds(3600),to=NOW.plusSeconds(3600);
  var first=assessments.saveAndFlush(new AssessmentEntity("course-a","Java Basics",null,60,3,NOW));
  var second=assessments.saveAndFlush(new AssessmentEntity("course-a","Java Advanced",null,70,3,NOW));
  var low=new AssessmentAttemptEntity(first.getId(),"learner-one",from.plusSeconds(10));
  low.submit(4,10,40,false,from.plusSeconds(100));
  var best=new AssessmentAttemptEntity(first.getId(),"learner-one",from.plusSeconds(20));
  best.submit(8,10,80,true,from.plusSeconds(200));
  var otherLearner=new AssessmentAttemptEntity(first.getId(),"learner-two",from.plusSeconds(30));
  otherLearner.submit(5,10,50,false,from.plusSeconds(300));
  var secondAssessment=new AssessmentAttemptEntity(second.getId(),"learner-one",from.plusSeconds(40));
  secondAssessment.submit(9,10,90,true,from.plusSeconds(400));
  var outsideRange=new AssessmentAttemptEntity(first.getId(),"learner-three",from.minusSeconds(100));
  outsideRange.submit(10,10,100,true,from.minusSeconds(50));
  attempts.saveAllAndFlush(java.util.List.of(low,best,otherLearner,secondAssessment,outsideRange));

  var result=attempts.summarizeCoursePerformance(from,to);

  assertThat(result).hasSize(1);
  var summary=result.getFirst();
  assertThat(summary.getCourseId()).isEqualTo("course-a");
  assertThat(summary.getAssessmentCount()).isEqualTo(2);
  assertThat(summary.getBestAttemptCount()).isEqualTo(3);
  assertThat(summary.getPassedAttemptCount()).isEqualTo(2);
  assertThat(summary.getAverageScorePercent()).isBetween(
    new java.math.BigDecimal("73.3"), new java.math.BigDecimal("73.4"));
 }

 @Test void persistsSelectedOptionIdsForAttemptAnswers(){
  var assessment=assessments.saveAndFlush(new AssessmentEntity("course-a","Java Basics",null,70,2,NOW));
  var attempt=attempts.saveAndFlush(new AssessmentAttemptEntity(assessment.getId(),"learner-subject",NOW));
  answers.saveAndFlush(new AssessmentAnswerEntity(attempt.getId(),"question-1",Set.of("option-a","option-b"),NOW));
  var answer=answers.findByAttemptIdAndQuestionId(attempt.getId(),"question-1").orElseThrow();
  assertThat(answer.getSelectedOptionIds()).containsExactlyInAnyOrder("option-a","option-b");
 }
}
