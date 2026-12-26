package io.prouzal.assessment.application;

import io.prouzal.assessment.application.port.CurrentLearner;
import io.prouzal.assessment.application.port.PublishedCourseLookup;
import io.prouzal.assessment.application.port.EnrollmentAccess;
import io.prouzal.assessment.domain.model.AssessmentStatus;
import io.prouzal.assessment.domain.model.AttemptStatus;
import io.prouzal.assessment.domain.model.QuestionType;
import io.prouzal.assessment.infrastructure.persistence.entity.*;
import io.prouzal.assessment.infrastructure.persistence.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AssessmentServiceTest {
 private static final Instant NOW=Instant.parse("2026-01-01T00:00:00Z");
 @Mock AssessmentRepository assessments;
 @Mock AssessmentQuestionRepository questions;
 @Mock AssessmentOptionRepository options;
 @Mock AssessmentAttemptRepository attempts;
 @Mock AssessmentAnswerRepository answers;
 @Mock CurrentLearner learner;
 @Mock PublishedCourseLookup courses;
 @Mock EnrollmentAccess enrollments;
 private AssessmentService service;
 @BeforeEach void setUp(){service=new AssessmentService(assessments,questions,options,attempts,answers,learner,courses,enrollments,Clock.fixed(NOW,ZoneOffset.UTC));}

 @Test void mapsCoursePerformanceProjectionToPrivacySafeSummary(){
  var row=mock(AssessmentAttemptRepository.CoursePerformanceProjection.class);
  when(row.getCourseId()).thenReturn("course-analytics");
  when(row.getAssessmentCount()).thenReturn(3L);
  when(row.getBestAttemptCount()).thenReturn(20L);
  when(row.getPassedAttemptCount()).thenReturn(15L);
  when(row.getAverageScorePercent()).thenReturn(new java.math.BigDecimal("81.456"));
  Instant from=NOW.minusSeconds(3600),to=NOW;
  when(attempts.summarizeCoursePerformance(from,to)).thenReturn(List.of(row));

  var result=service.coursePerformanceSummaries(from,to);

  assertThat(result).singleElement().satisfies(summary->{
   assertThat(summary.courseId()).isEqualTo("course-analytics");
   assertThat(summary.assessmentCount()).isEqualTo(3);
   assertThat(summary.bestAttemptCount()).isEqualTo(20);
   assertThat(summary.passedAttemptCount()).isEqualTo(15);
   assertThat(summary.averageScorePercent()).isEqualByComparingTo("81.46");
   assertThat(summary.passRatePercent()).isEqualByComparingTo("75.00");
  });
 }

 @Test void mapsOfferingPerformanceProjectionToPrivacySafeSummary(){
  var row=mock(AssessmentAttemptRepository.OfferingPerformanceProjection.class);
  when(row.getOfferingId()).thenReturn("offering-1");
  when(row.getAssessmentCount()).thenReturn(4L);
  when(row.getParticipantCount()).thenReturn(12L);
  when(row.getBestAttemptCount()).thenReturn(20L);
  when(row.getPassedAttemptCount()).thenReturn(15L);
  when(row.getAverageScorePercent()).thenReturn(new java.math.BigDecimal("81.456"));
  Instant from=NOW.minusSeconds(3600),to=NOW;
  when(attempts.summarizeOfferingPerformance(from,to)).thenReturn(List.of(row));

  var result=service.offeringPerformanceSummaries(from,to);

  assertThat(result).singleElement().satisfies(summary->{
   assertThat(summary.offeringId()).isEqualTo("offering-1");
   assertThat(summary.assessmentCount()).isEqualTo(4);
   assertThat(summary.participantCount()).isEqualTo(12);
   assertThat(summary.bestAttemptCount()).isEqualTo(20);
   assertThat(summary.passedAttemptCount()).isEqualTo(15);
   assertThat(summary.averageScorePercent()).isEqualByComparingTo("81.46");
   assertThat(summary.passRatePercent()).isEqualByComparingTo("75.00");
  });
 }

 @Test void rejectsInvalidOfferingPerformanceRange(){
  org.assertj.core.api.Assertions.assertThatThrownBy(()->service.offeringPerformanceSummaries(NOW,NOW))
    .isInstanceOf(IllegalArgumentException.class);
  verifyNoInteractions(attempts);
 }

 @Test void exposesBestSubmittedAttemptPerAssessmentGroupedByCourse(){
  String subject="learner-summary";
  var firstAssessment=new AssessmentEntity("course-1","Assessment A",null,60,3,NOW);
  var secondAssessment=new AssessmentEntity("course-1","Assessment B",null,60,3,NOW);
  var lower=new AssessmentAttemptEntity(firstAssessment.getId(),subject,NOW.minusSeconds(120));
  lower.submit(5,10,50,false,NOW.minusSeconds(60));
  var best=new AssessmentAttemptEntity(firstAssessment.getId(),subject,NOW.minusSeconds(90));
  best.submit(8,10,80,true,NOW.minusSeconds(30));
  var other=new AssessmentAttemptEntity(secondAssessment.getId(),subject,NOW.minusSeconds(80));
  other.submit(6,10,60,true,NOW.minusSeconds(20));
  when(attempts.findAllByLearnerSubjectAndStatus(subject,AttemptStatus.SUBMITTED))
    .thenReturn(List.of(lower,best,other));
  when(assessments.findAllById(any(Iterable.class))).thenReturn(List.of(firstAssessment,secondAssessment));

  var result=service.learnerGradeSummaries(subject);

  assertThat(result).hasSize(1);
  assertThat(result.get(0).courseId()).isEqualTo("course-1");
  assertThat(result.get(0).assessmentCount()).isEqualTo(2);
  assertThat(result.get(0).earnedPoints()).isEqualTo(14);
  assertThat(result.get(0).totalPoints()).isEqualTo(20);
  assertThat(result.get(0).percentage()).isEqualByComparingTo("70.00");
 }

 @Test void exposesTeacherSummariesScopedToAuthorizedLearnersAndCourses(){
  String learnerA="learner-a", learnerB="learner-b";
  var assessmentA=new AssessmentEntity("course-1","Assessment A",null,60,3,NOW);
  var assessmentB=new AssessmentEntity("course-2","Assessment B",null,60,3,NOW);
  var aLow=new AssessmentAttemptEntity(assessmentA.getId(),learnerA,NOW.minusSeconds(90));
  aLow.submit(4,10,40,false,NOW.minusSeconds(60));
  var aBest=new AssessmentAttemptEntity(assessmentA.getId(),learnerA,NOW.minusSeconds(80));
  aBest.submit(8,10,80,true,NOW.minusSeconds(30));
  var bAttempt=new AssessmentAttemptEntity(assessmentA.getId(),learnerB,NOW.minusSeconds(70));
  bAttempt.submit(6,10,60,true,NOW.minusSeconds(20));
  var otherCourse=new AssessmentAttemptEntity(assessmentB.getId(),learnerA,NOW.minusSeconds(50));
  otherCourse.submit(10,10,100,true,NOW.minusSeconds(10));
  when(attempts.findTeacherGradeAttempts(List.of(learnerA,learnerB),AttemptStatus.SUBMITTED,List.of("course-1")))
    .thenReturn(List.of(aLow,aBest,bAttempt,otherCourse));
  when(assessments.findAllById(any(Iterable.class))).thenReturn(List.of(assessmentA,assessmentB));

  var result=service.teacherGradeSummaries(List.of(learnerA,learnerB),List.of("course-1"));

  assertThat(result).hasSize(2);
  assertThat(result).extracting("learnerSubject").containsExactlyInAnyOrder(learnerA,learnerB);
  assertThat(result).allSatisfy(summary -> {
   assertThat(summary.courseId()).isEqualTo("course-1");
   assertThat(summary.assessmentCount()).isEqualTo(1);
  });
  assertThat(result).filteredOn(summary -> summary.learnerSubject().equals(learnerA))
    .singleElement().satisfies(summary -> {
      assertThat(summary.earnedPoints()).isEqualTo(8);
      assertThat(summary.percentage()).isEqualByComparingTo("80.00");
    });
 }

 @Test void gradesOnlyExactCorrectOptionSetsAndPersistsPassDecision(){
  String assessmentId="assessment-1",attemptId="attempt-1",subject="learner-subject";
  var assessment=new AssessmentEntity("course-1","Java Basics",null,70,3,NOW);assessment.publish(NOW);
  var attempt=new AssessmentAttemptEntity(assessmentId,subject,NOW);
  var q1=new AssessmentQuestionEntity(assessmentId,"Which is Java?",QuestionType.SINGLE_CHOICE,5,1,NOW);
  var q2=new AssessmentQuestionEntity(assessmentId,"Select all correct",QuestionType.MULTIPLE_CHOICE,5,2,NOW);
  var q1Correct=new AssessmentOptionEntity(q1.getId(),"Java",true,1);
  var q1Wrong=new AssessmentOptionEntity(q1.getId(),"Python",false,2);
  var q2CorrectA=new AssessmentOptionEntity(q2.getId(),"A",true,1);
  var q2CorrectB=new AssessmentOptionEntity(q2.getId(),"B",true,2);
  var q2Wrong=new AssessmentOptionEntity(q2.getId(),"C",false,3);
  when(learner.subject()).thenReturn(subject);
  when(attempts.findByIdAndLearnerSubject(attemptId,subject)).thenReturn(Optional.of(attempt));
  when(assessments.findById(assessmentId)).thenReturn(Optional.of(assessment));
  when(questions.findAllByAssessmentIdOrderByOrderAsc(assessmentId)).thenReturn(List.of(q1,q2));
  when(options.findAllByQuestionIdOrderByOrderAsc(q1.getId())).thenReturn(List.of(q1Correct,q1Wrong));
  when(options.findAllByQuestionIdOrderByOrderAsc(q2.getId())).thenReturn(List.of(q2CorrectA,q2CorrectB,q2Wrong));
  when(answers.findByAttemptIdAndQuestionId(attemptId,q1.getId())).thenReturn(Optional.of(new AssessmentAnswerEntity(attemptId,q1.getId(),Set.of(q1Correct.getId()),NOW)));
  when(answers.findByAttemptIdAndQuestionId(attemptId,q2.getId())).thenReturn(Optional.of(new AssessmentAnswerEntity(attemptId,q2.getId(),Set.of(q2CorrectA.getId(),q2Wrong.getId()),NOW)));
  when(attempts.save(any(AssessmentAttemptEntity.class))).thenAnswer(invocation->invocation.getArgument(0));

  var result=service.submit(attemptId);

  assertThat(result.status()).isEqualTo(AttemptStatus.SUBMITTED);
  assertThat(result.earnedPoints()).isEqualTo(5);
  assertThat(result.totalPoints()).isEqualTo(10);
  assertThat(result.scorePercent()).isEqualTo(50);
  assertThat(result.passed()).isFalse();
  verify(attempts).save(attempt);
 }

 @Test void submittingAnAlreadySubmittedAttemptIsIdempotent(){
  String attemptId="attempt-2",subject="learner-subject";
  var attempt=new AssessmentAttemptEntity("assessment-1",subject,NOW);
  attempt.submit(8,10,80,true,NOW);
  when(learner.subject()).thenReturn(subject);
  when(attempts.findByIdAndLearnerSubject(attemptId,subject)).thenReturn(Optional.of(attempt));

  var result=service.submit(attemptId);

  assertThat(result.status()).isEqualTo(AttemptStatus.SUBMITTED);
  assertThat(result.scorePercent()).isEqualTo(80);
  verify(attempts,never()).save(any(AssessmentAttemptEntity.class));
  verifyNoInteractions(assessments,questions,options,answers);
 }

 @Test void capturesEnrollmentOfferingOnNewAssessmentAttempt(){
  String assessmentId="assessment-offering",subject="learner-subject";
  String offeringId="f4f4f4f4-1111-4111-8111-f4f4f4f4f4f4";
  var assessment=new AssessmentEntity("course-1","Classroom assessment",null,70,3,NOW);assessment.publish(NOW);
  when(learner.subject()).thenReturn(subject);
  when(assessments.findByIdForUpdate(assessmentId)).thenReturn(Optional.of(assessment));
  when(courses.isPublished("course-1")).thenReturn(true);
  when(enrollments.canAccess(subject,"course-1")).thenReturn(true);
  when(enrollments.offeringId(subject,"course-1")).thenReturn(Optional.of(offeringId));
  when(attempts.countByLearnerSubjectAndAssessmentId(subject,assessmentId)).thenReturn(0L);
  when(questions.countByAssessmentId(assessmentId)).thenReturn(1L);
  when(attempts.save(any(AssessmentAttemptEntity.class))).thenAnswer(invocation->invocation.getArgument(0));

  var result=service.startAttempt(assessmentId);

  var captor=org.mockito.ArgumentCaptor.forClass(AssessmentAttemptEntity.class);
  verify(attempts).save(captor.capture());
  assertThat(captor.getValue().getOfferingId()).isEqualTo(offeringId);
  assertThat(result.status()).isEqualTo(AttemptStatus.IN_PROGRESS);
 }


 @Test void setsExactExpiryTimestampWhenStartingTimedAssessment(){
  String assessmentId="assessment-timed-start",subject="learner-subject";
  var assessment=new AssessmentEntity("course-1","Timed exam",null,70,2,45,NOW);assessment.publish(NOW);
  when(learner.subject()).thenReturn(subject);
  when(assessments.findByIdForUpdate(assessmentId)).thenReturn(Optional.of(assessment));
  when(courses.isPublished("course-1")).thenReturn(true);
  when(enrollments.canAccess(subject,"course-1")).thenReturn(true);
  when(enrollments.offeringId(subject,"course-1")).thenReturn(Optional.empty());
  when(attempts.countByLearnerSubjectAndAssessmentId(subject,assessmentId)).thenReturn(0L);
  when(questions.countByAssessmentId(assessmentId)).thenReturn(1L);
  when(attempts.save(any(AssessmentAttemptEntity.class))).thenAnswer(invocation->invocation.getArgument(0));

  var result=service.startAttempt(assessmentId);

  assertThat(result.startedAt()).isEqualTo(NOW);
  assertThat(result.expiresAt()).isEqualTo(NOW.plusSeconds(45*60L));
  assertThat(result.timedOut()).isFalse();
  assertThat(result.status()).isEqualTo(AttemptStatus.IN_PROGRESS);
 }

 @Test void capturesExplicitlySelectedOfferingWhenLearnerHasMultipleClassEnrollments(){
  String assessmentId="assessment-selected-offering",subject="learner-subject";
  String offeringId="f4f4f4f4-1111-4111-8111-f4f4f4f4f4f4";
  var assessment=new AssessmentEntity("course-1","Classroom assessment",null,70,3,NOW);assessment.publish(NOW);
  when(learner.subject()).thenReturn(subject);
  when(assessments.findByIdForUpdate(assessmentId)).thenReturn(Optional.of(assessment));
  when(courses.isPublished("course-1")).thenReturn(true);
  when(enrollments.canAccess(subject,"course-1",offeringId)).thenReturn(true);
  when(attempts.countByLearnerSubjectAndAssessmentId(subject,assessmentId)).thenReturn(0L);
  when(questions.countByAssessmentId(assessmentId)).thenReturn(1L);
  when(attempts.save(any(AssessmentAttemptEntity.class))).thenAnswer(invocation->invocation.getArgument(0));

  service.startAttempt(assessmentId,offeringId);

  var captor=org.mockito.ArgumentCaptor.forClass(AssessmentAttemptEntity.class);
  verify(attempts).save(captor.capture());
  assertThat(captor.getValue().getOfferingId()).isEqualTo(offeringId);
  verify(enrollments).canAccess(subject,"course-1",offeringId);
  verify(enrollments,never()).offeringId(subject,"course-1");
 }

 @Test void refusesToStartAnAttemptWhenLearnerReachedTheConfiguredLimit(){
  String assessmentId="assessment-limit",subject="learner-subject";
  var assessment=new AssessmentEntity("course-1","Java Basics",null,70,2,NOW);assessment.publish(NOW);
  when(learner.subject()).thenReturn(subject);
  when(assessments.findByIdForUpdate(assessmentId)).thenReturn(Optional.of(assessment));
  when(courses.isPublished("course-1")).thenReturn(true);
  when(enrollments.canAccess(subject,"course-1")).thenReturn(true);
  when(attempts.countByLearnerSubjectAndAssessmentId(subject,assessmentId)).thenReturn(2L);

  org.assertj.core.api.Assertions.assertThatThrownBy(()->service.startAttempt(assessmentId))
    .isInstanceOf(org.springframework.web.server.ResponseStatusException.class)
    .hasMessageContaining("Maximum attempts reached");
  verify(attempts,never()).save(any(AssessmentAttemptEntity.class));
  verify(questions,never()).countByAssessmentId(anyString());
 }

 @Test void refusesToStartAnAttemptWithoutEnrollment(){
  var assessment=new AssessmentEntity("course-1","Java Basics",null,70,2,NOW);assessment.publish(NOW);
  when(learner.subject()).thenReturn("learner-subject");
  when(assessments.findByIdForUpdate("assessment-1")).thenReturn(Optional.of(assessment));
  when(courses.isPublished("course-1")).thenReturn(true);
  when(enrollments.canAccess("learner-subject","course-1")).thenReturn(false);
  org.assertj.core.api.Assertions.assertThatThrownBy(()->service.startAttempt("assessment-1"))
    .isInstanceOf(org.springframework.web.server.ResponseStatusException.class)
    .hasMessageContaining("Course enrollment required");
  verify(attempts,never()).save(any());
 }

 @Test void rejectsAnswersContainingAnOptionFromAnotherQuestion(){
  String attemptId="attempt-answer",assessmentId="assessment-1",questionId="question-1",subject="learner-subject";
  var attempt=new AssessmentAttemptEntity(assessmentId,subject,NOW);
  var question=new AssessmentQuestionEntity(assessmentId,"Choose Java",QuestionType.SINGLE_CHOICE,5,1,NOW);
  var validOption=new AssessmentOptionEntity(questionId,"Java",true,1);
  when(learner.subject()).thenReturn(subject);
  when(attempts.findByIdAndLearnerSubject(attemptId,subject)).thenReturn(Optional.of(attempt));
  when(questions.findByIdAndAssessmentId(questionId,assessmentId)).thenReturn(Optional.of(question));
  when(options.findAllByQuestionIdOrderByOrderAsc(questionId)).thenReturn(List.of(validOption));

  org.assertj.core.api.Assertions.assertThatThrownBy(()->service.answer(attemptId,questionId,
      new io.prouzal.assessment.api.dto.AnswerRequest(Set.of("option-from-another-question"))))
    .isInstanceOf(org.springframework.web.server.ResponseStatusException.class)
    .hasMessageContaining("Selected option does not belong");
  verify(answers,never()).save(any());
 }

 @Test void rejectsAnsweringAQuestionOutsideTheAttemptAssessment(){
  String attemptId="attempt-answer",assessmentId="assessment-1",questionId="foreign-question",subject="learner-subject";
  var attempt=new AssessmentAttemptEntity(assessmentId,subject,NOW);
  when(learner.subject()).thenReturn(subject);
  when(attempts.findByIdAndLearnerSubject(attemptId,subject)).thenReturn(Optional.of(attempt));
  when(questions.findByIdAndAssessmentId(questionId,assessmentId)).thenReturn(Optional.empty());

  org.assertj.core.api.Assertions.assertThatThrownBy(()->service.answer(attemptId,questionId,
      new io.prouzal.assessment.api.dto.AnswerRequest(Set.of("option-1"))))
    .isInstanceOf(org.springframework.web.server.ResponseStatusException.class)
    .hasMessageContaining("Question not found in this assessment");
  verify(answers,never()).save(any());
 }


 @Test void acceptsTextForEssayAnswersAndPersistsIt(){
  String attemptId="essay-attempt",questionId="essay-question",subject="learner-subject";
  var attempt=new AssessmentAttemptEntity("assessment-essay",subject,NOW);
  var question=new AssessmentQuestionEntity("assessment-essay","Explain polymorphism",QuestionType.ESSAY,10,1,NOW);
  when(learner.subject()).thenReturn(subject);
  when(attempts.findByIdAndLearnerSubject(attemptId,subject)).thenReturn(Optional.of(attempt));
  when(questions.findByIdAndAssessmentId(questionId,"assessment-essay")).thenReturn(Optional.of(question));
  when(answers.findByAttemptIdAndQuestionId(attemptId,questionId)).thenReturn(Optional.empty());
  when(answers.save(any(AssessmentAnswerEntity.class))).thenAnswer(invocation->invocation.getArgument(0));

  service.answer(attemptId,questionId,new io.prouzal.assessment.api.dto.AnswerRequest(Set.of(),"Polymorphism allows different implementations through a common interface."));

  var captor=org.mockito.ArgumentCaptor.forClass(AssessmentAnswerEntity.class);
  verify(answers).save(captor.capture());
  assertThat(captor.getValue().getTextAnswer()).contains("common interface");
  assertThat(captor.getValue().getSelectedOptionIds()).isEmpty();
 }

 @Test void movesMixedObjectiveAndEssayAttemptToAwaitingReview(){
  String attemptId="essay-attempt",subject="learner-subject";
  var attempt=new AssessmentAttemptEntity("assessment-essay",subject,NOW);
  var objective=new AssessmentQuestionEntity("assessment-essay","Select Java",QuestionType.SINGLE_CHOICE,5,1,NOW);
  var essay=new AssessmentQuestionEntity("assessment-essay","Explain Java",QuestionType.ESSAY,10,2,NOW);
  var correct=new AssessmentOptionEntity(objective.getId(),"Java",true,1);
  when(learner.subject()).thenReturn(subject);
  when(attempts.findByIdAndLearnerSubject(attemptId,subject)).thenReturn(Optional.of(attempt));
  when(questions.findAllByAssessmentIdOrderByOrderAsc("assessment-essay")).thenReturn(List.of(objective,essay));
  when(options.findAllByQuestionIdOrderByOrderAsc(objective.getId())).thenReturn(List.of(correct));
  when(answers.findByAttemptIdAndQuestionId(attemptId,objective.getId()))
    .thenReturn(Optional.of(new AssessmentAnswerEntity(attemptId,objective.getId(),Set.of(correct.getId()),NOW)));
  when(attempts.save(any(AssessmentAttemptEntity.class))).thenAnswer(invocation->invocation.getArgument(0));

  var result=service.submit(attemptId);

  assertThat(result.status()).isEqualTo(AttemptStatus.AWAITING_REVIEW);
  assertThat(result.earnedPoints()).isEqualTo(5);
  assertThat(result.totalPoints()).isEqualTo(15);
  assertThat(result.passed()).isNull();
 }

 @Test void teacherCanGradeEveryEssayQuestionAndFinalizeTheAttempt(){
  String attemptId="essay-attempt",subject="learner-subject";
  var assessment=new AssessmentEntity("course-1","Written exam",null,60,1,NOW);
  var attempt=new AssessmentAttemptEntity(assessment.getId(),subject,NOW);
  Instant originalSubmission=NOW.minusSeconds(30);attempt.awaitReview(4,10,originalSubmission);
  var essay=new AssessmentQuestionEntity(assessment.getId(),"Explain",QuestionType.ESSAY,6,1,NOW);
  when(attempts.findById(attemptId)).thenReturn(Optional.of(attempt));
  when(questions.findAllByAssessmentIdOrderByOrderAsc(assessment.getId())).thenReturn(List.of(essay));
  when(answers.findByAttemptIdAndQuestionId(attemptId,essay.getId())).thenReturn(Optional.empty());
  when(answers.save(any(AssessmentAnswerEntity.class))).thenAnswer(invocation->invocation.getArgument(0));
  when(assessments.findById(assessment.getId())).thenReturn(Optional.of(assessment));
  when(attempts.save(any(AssessmentAttemptEntity.class))).thenAnswer(invocation->invocation.getArgument(0));

  var result=service.gradeAttempt(attemptId,new io.prouzal.assessment.api.dto.GradeAttemptRequest(List.of(
    new io.prouzal.assessment.api.dto.EssayGradeRequest(essay.getId(),5,"Good reasoning"))));

  assertThat(result.status()).isEqualTo(AttemptStatus.SUBMITTED);
  assertThat(result.earnedPoints()).isEqualTo(9);
  assertThat(result.totalPoints()).isEqualTo(10);
  assertThat(result.scorePercent()).isEqualTo(90);
  assertThat(result.passed()).isTrue();
  assertThat(result.submittedAt()).isEqualTo(originalSubmission);
  var saved=org.mockito.ArgumentCaptor.forClass(AssessmentAnswerEntity.class);
  verify(answers).save(saved.capture());
  assertThat(saved.getValue().getManualScore()).isEqualTo(5);
  assertThat(saved.getValue().getTeacherFeedback()).isEqualTo("Good reasoning");
 }

 @Test void rejectsManualGradesAboveQuestionMaximum(){
  String attemptId="essay-attempt";
  var attempt=new AssessmentAttemptEntity("assessment-essay","learner",NOW);
  attempt.awaitReview(0,5,NOW);
  var essay=new AssessmentQuestionEntity("assessment-essay","Explain",QuestionType.ESSAY,5,1,NOW);
  when(attempts.findById(attemptId)).thenReturn(Optional.of(attempt));
  when(questions.findAllByAssessmentIdOrderByOrderAsc("assessment-essay")).thenReturn(List.of(essay));

  org.assertj.core.api.Assertions.assertThatThrownBy(()->service.gradeAttempt(attemptId,
    new io.prouzal.assessment.api.dto.GradeAttemptRequest(List.of(
      new io.prouzal.assessment.api.dto.EssayGradeRequest(essay.getId(),6,null)))))
    .isInstanceOf(org.springframework.web.server.ResponseStatusException.class)
    .hasMessageContaining("within the question maximum");
  verify(attempts,never()).save(any());
 }

 @Test void automaticallyFinalizesExpiredObjectiveAttemptAndPreservesSavedAnswers(){
  String attemptId="timed-attempt",assessmentId="timed-assessment",subject="timed-learner";
  var assessment=new AssessmentEntity("course-1","Timed exam",null,70,1,30,NOW);
  var attempt=new AssessmentAttemptEntity(assessmentId,subject,null,NOW.minusSeconds(1801),NOW.minusSeconds(1));
  var question=new AssessmentQuestionEntity(assessmentId,"Choose Java",QuestionType.SINGLE_CHOICE,10,1,NOW);
  var correct=new AssessmentOptionEntity(question.getId(),"Java",true,1);
  when(learner.subject()).thenReturn(subject);
  when(attempts.findByIdAndLearnerSubject(attemptId,subject)).thenReturn(Optional.of(attempt));
  when(questions.findAllByAssessmentIdOrderByOrderAsc(assessmentId)).thenReturn(List.of(question));
  when(options.findAllByQuestionIdOrderByOrderAsc(question.getId())).thenReturn(List.of(correct));
  when(answers.findByAttemptIdAndQuestionId(attempt.getId(),question.getId()))
    .thenReturn(Optional.of(new AssessmentAnswerEntity(attempt.getId(),question.getId(),Set.of(correct.getId()),NOW.minusSeconds(10))));
  when(assessments.findById(assessmentId)).thenReturn(Optional.of(assessment));

  var result=service.getAttempt(attemptId);

  assertThat(result.status()).isEqualTo(AttemptStatus.SUBMITTED);
  assertThat(result.timedOut()).isTrue();
  assertThat(result.expiresAt()).isEqualTo(NOW.minusSeconds(1));
  assertThat(result.earnedPoints()).isEqualTo(10);
  assertThat(result.scorePercent()).isEqualTo(100);
  verify(attempts).save(attempt);
  verify(answers,never()).save(any());
 }

 @Test void backgroundFinalizerMovesExpiredEssayAttemptsToManualReviewAndKeepsAnswers(){
  String attemptId="expired-essay-attempt",assessmentId="expired-essay-assessment",subject="learner-subject";
  var attempt=new AssessmentAttemptEntity(assessmentId,subject,null,NOW.minusSeconds(1801),NOW.minusSeconds(1));
  var essay=new AssessmentQuestionEntity(assessmentId,"Explain the design",QuestionType.ESSAY,10,1,NOW);
  when(attempts.findTop100ByStatusAndExpiresAtLessThanEqualOrderByExpiresAtAsc("IN_PROGRESS",NOW))
    .thenReturn(List.of(attempt));
  when(questions.findAllByAssessmentIdOrderByOrderAsc(assessmentId)).thenReturn(List.of(essay));
  when(attempts.save(any(AssessmentAttemptEntity.class))).thenAnswer(invocation->invocation.getArgument(0));

  int finalized=service.finalizeExpiredAttempts();

  assertThat(finalized).isEqualTo(1);
  assertThat(attempt.getStatus()).isEqualTo(AttemptStatus.AWAITING_REVIEW);
  assertThat(attempt.isTimedOut()).isTrue();
  assertThat(attempt.getEarnedPoints()).isZero();
  assertThat(attempt.getTotalPoints()).isEqualTo(10);
  verifyNoInteractions(answers);
  verify(attempts).save(attempt);
  verify(answers,never()).save(any());
 }

 @Test void backgroundFinalizerDoesNotTouchUnexpiredAttempts(){
  when(attempts.findTop100ByStatusAndExpiresAtLessThanEqualOrderByExpiresAtAsc("IN_PROGRESS",NOW))
    .thenReturn(List.of());

  assertThat(service.finalizeExpiredAttempts()).isZero();

  verify(attempts,never()).save(any());
  verifyNoInteractions(questions,options,answers);
 }

 @Test void rejectsLateAnswerByFinalizingAttemptWithoutPersistingLateInput(){
  String attemptId="late-answer-attempt",assessmentId="late-answer-assessment",subject="learner-subject";
  var assessment=new AssessmentEntity("course-1","Timed exam",null,70,1,30,NOW);assessment.publish(NOW);
  var attempt=new AssessmentAttemptEntity(assessmentId,subject,null,NOW.minusSeconds(1801),NOW.minusSeconds(1));
  var question=new AssessmentQuestionEntity(assessmentId,"Choose Java",QuestionType.SINGLE_CHOICE,10,1,NOW);
  var correct=new AssessmentOptionEntity(question.getId(),"Java",true,1);
  when(learner.subject()).thenReturn(subject);
  when(attempts.findByIdAndLearnerSubject(attemptId,subject)).thenReturn(Optional.of(attempt));
  when(questions.findAllByAssessmentIdOrderByOrderAsc(assessmentId)).thenReturn(List.of(question));
  when(options.findAllByQuestionIdOrderByOrderAsc(question.getId())).thenReturn(List.of(correct));
  when(assessments.findById(assessmentId)).thenReturn(Optional.of(assessment));

  var result=service.answer(attemptId,question.getId(),new io.prouzal.assessment.api.dto.AnswerRequest(Set.of(correct.getId())));

  assertThat(result.status()).isEqualTo(AttemptStatus.SUBMITTED);
  assertThat(result.timedOut()).isTrue();
  assertThat(result.earnedPoints()).isZero();
  verify(answers,never()).save(any());
  verify(attempts).save(attempt);
 }

 @Test void submitAfterDeadlineUsesSavedAnswersAndDoesNotAcceptNewInput(){
  String attemptId="late-submit-attempt",assessmentId="late-submit-assessment",subject="learner-subject";
  var assessment=new AssessmentEntity("course-1","Timed exam",null,70,1,30,NOW);assessment.publish(NOW);
  var attempt=new AssessmentAttemptEntity(assessmentId,subject,null,NOW.minusSeconds(1801),NOW.minusSeconds(1));
  var question=new AssessmentQuestionEntity(assessmentId,"Choose Java",QuestionType.SINGLE_CHOICE,10,1,NOW);
  var correct=new AssessmentOptionEntity(question.getId(),"Java",true,1);
  when(learner.subject()).thenReturn(subject);
  when(attempts.findByIdAndLearnerSubject(attemptId,subject)).thenReturn(Optional.of(attempt));
  when(questions.findAllByAssessmentIdOrderByOrderAsc(assessmentId)).thenReturn(List.of(question));
  when(options.findAllByQuestionIdOrderByOrderAsc(question.getId())).thenReturn(List.of(correct));
  when(answers.findByAttemptIdAndQuestionId(attempt.getId(),question.getId()))
    .thenReturn(Optional.of(new AssessmentAnswerEntity(attempt.getId(),question.getId(),Set.of(correct.getId()),NOW.minusSeconds(10))));
  when(assessments.findById(assessmentId)).thenReturn(Optional.of(assessment));

  var result=service.submit(attemptId);

  assertThat(result.status()).isEqualTo(AttemptStatus.SUBMITTED);
  assertThat(result.timedOut()).isTrue();
  assertThat(result.earnedPoints()).isEqualTo(10);
  assertThat(result.scorePercent()).isEqualTo(100);
  verify(answers,never()).save(any());
  verify(attempts).save(attempt);
 }


 @Test void leavesAttemptDeadlineNullForUnlimitedAssessment(){
  String assessmentId="assessment-unlimited",subject="learner-subject";
  var assessment=new AssessmentEntity("course-1","Unlimited exam",null,70,2,0,NOW);assessment.publish(NOW);
  when(learner.subject()).thenReturn(subject);
  when(assessments.findByIdForUpdate(assessmentId)).thenReturn(Optional.of(assessment));
  when(courses.isPublished("course-1")).thenReturn(true);
  when(enrollments.canAccess(subject,"course-1")).thenReturn(true);
  when(enrollments.offeringId(subject,"course-1")).thenReturn(Optional.empty());
  when(attempts.countByLearnerSubjectAndAssessmentId(subject,assessmentId)).thenReturn(0L);
  when(questions.countByAssessmentId(assessmentId)).thenReturn(1L);
  when(attempts.save(any(AssessmentAttemptEntity.class))).thenAnswer(invocation->invocation.getArgument(0));

  var result=service.startAttempt(assessmentId);

  assertThat(result.expiresAt()).isNull();
  assertThat(result.timedOut()).isFalse();
  assertThat(result.status()).isEqualTo(AttemptStatus.IN_PROGRESS);
 }

 @Test void rejectsAssessmentDurationBeyondEightHours(){
  org.assertj.core.api.Assertions.assertThatThrownBy(() ->
    new AssessmentEntity("course-1","Too long",null,70,2,481,NOW))
    .isInstanceOf(IllegalArgumentException.class)
    .hasMessageContaining("duration policy");
 }


 @Test void allowsClearingAnEssayDraftWhileAttemptIsInProgress(){
  String subject="learner-subject";
  var assessment=new AssessmentEntity("course-1","Essay exam",null,70,1,30,NOW);assessment.publish(NOW);
  var attempt=new AssessmentAttemptEntity(assessment.getId(),subject,null,NOW,NOW.plusSeconds(1800));
  var question=new AssessmentQuestionEntity(assessment.getId(),"Explain",QuestionType.ESSAY,10,1,NOW);
  var existing=new AssessmentAnswerEntity(attempt.getId(),question.getId(),Set.of(),"Earlier draft",NOW.minusSeconds(30));
  when(learner.subject()).thenReturn(subject);
  when(attempts.findByIdAndLearnerSubject(attempt.getId(),subject)).thenReturn(Optional.of(attempt));
  when(questions.findByIdAndAssessmentId(question.getId(),assessment.getId())).thenReturn(Optional.of(question));
  when(answers.findByAttemptIdAndQuestionId(attempt.getId(),question.getId())).thenReturn(Optional.of(existing));
  when(answers.save(any(AssessmentAnswerEntity.class))).thenAnswer(invocation->invocation.getArgument(0));

  service.answer(attempt.getId(),question.getId(),new io.prouzal.assessment.api.dto.AnswerRequest(Set.of(),"   "));

  assertThat(existing.getTextAnswer()).isNull();
  verify(answers).save(existing);
 }


 @Test void allowsClearingSelectedOptionsInMultipleChoiceDraft(){
  String attemptId="multi-choice-attempt",assessmentId="multi-choice-assessment",questionId="multi-choice-question",subject="learner-subject";
  var attempt=new AssessmentAttemptEntity(assessmentId,subject,NOW);
  var question=new AssessmentQuestionEntity(assessmentId,"Choose all",QuestionType.MULTIPLE_CHOICE,5,1,NOW);
  var option=new AssessmentOptionEntity(questionId,"Java",true,1);
  var existing=new AssessmentAnswerEntity(attemptId,questionId,Set.of(option.getId()),NOW);
  when(learner.subject()).thenReturn(subject);
  when(attempts.findByIdAndLearnerSubject(attemptId,subject)).thenReturn(Optional.of(attempt));
  when(questions.findByIdAndAssessmentId(questionId,assessmentId)).thenReturn(Optional.of(question));
  when(options.findAllByQuestionIdOrderByOrderAsc(questionId)).thenReturn(List.of(option));
  when(answers.findByAttemptIdAndQuestionId(attemptId,questionId)).thenReturn(Optional.of(existing));
  when(answers.save(any(AssessmentAnswerEntity.class))).thenAnswer(invocation->invocation.getArgument(0));

  service.answer(attemptId,questionId,new io.prouzal.assessment.api.dto.AnswerRequest(Set.of()));

  assertThat(existing.getSelectedOptionIds()).isEmpty();
  verify(answers).save(existing);
 }

}
