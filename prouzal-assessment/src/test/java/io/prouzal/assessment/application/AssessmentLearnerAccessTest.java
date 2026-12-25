package io.prouzal.assessment.application;

import io.prouzal.assessment.application.port.CurrentLearner;
import io.prouzal.assessment.application.port.EnrollmentAccess;
import io.prouzal.assessment.application.port.PublishedCourseLookup;
import io.prouzal.assessment.domain.model.QuestionType;
import io.prouzal.assessment.infrastructure.persistence.entity.AssessmentEntity;
import io.prouzal.assessment.infrastructure.persistence.entity.AssessmentOptionEntity;
import io.prouzal.assessment.infrastructure.persistence.entity.AssessmentQuestionEntity;
import io.prouzal.assessment.infrastructure.persistence.repository.AssessmentAnswerRepository;
import io.prouzal.assessment.infrastructure.persistence.repository.AssessmentAttemptRepository;
import io.prouzal.assessment.infrastructure.persistence.repository.AssessmentOptionRepository;
import io.prouzal.assessment.infrastructure.persistence.repository.AssessmentQuestionRepository;
import io.prouzal.assessment.infrastructure.persistence.repository.AssessmentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class AssessmentLearnerAccessTest {
    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");
    private static final String LEARNER = "learner-one";
    private static final String ASSESSMENT_ID = "assessment-1";
    private static final String COURSE_ID = "course-1";
    private final AssessmentRepository assessments = mock(AssessmentRepository.class);
    private final AssessmentQuestionRepository questions = mock(AssessmentQuestionRepository.class);
    private final AssessmentOptionRepository options = mock(AssessmentOptionRepository.class);
    private final AssessmentAttemptRepository attempts = mock(AssessmentAttemptRepository.class);
    private final AssessmentAnswerRepository answers = mock(AssessmentAnswerRepository.class);
    private final CurrentLearner learner = mock(CurrentLearner.class);
    private final PublishedCourseLookup courses = mock(PublishedCourseLookup.class);
    private final EnrollmentAccess enrollments = mock(EnrollmentAccess.class);
    private AssessmentService service;

    @BeforeEach
    void setUp() {
        service = new AssessmentService(assessments, questions, options, attempts, answers, learner, courses,
                enrollments, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void refusesToExposeQuestionsWhenCurrentLearnerIsNotEnrolled() {
        var assessment = publishedAssessment();
        when(learner.subject()).thenReturn(LEARNER);
        when(assessments.findById(ASSESSMENT_ID)).thenReturn(Optional.of(assessment));
        when(courses.isPublished(COURSE_ID)).thenReturn(true);
        when(enrollments.canAccess(LEARNER, COURSE_ID)).thenReturn(false);

        assertThatThrownBy(() -> service.learnerQuestions(ASSESSMENT_ID, 0, 20))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN));

        verifyNoInteractions(questions, options);
    }

    @Test
    void returnsLearnerSafeQuestionOptionsWithoutCorrectAnswerMetadata() {
        var assessment = publishedAssessment();
        var question = new AssessmentQuestionEntity(ASSESSMENT_ID, "Which option is Java?", 
                QuestionType.SINGLE_CHOICE, 5, 1, NOW);
        var correct = new AssessmentOptionEntity(question.getId(), "Java", true, 1);
        var incorrect = new AssessmentOptionEntity(question.getId(), "Python", false, 2);
        when(learner.subject()).thenReturn(LEARNER);
        when(assessments.findById(ASSESSMENT_ID)).thenReturn(Optional.of(assessment));
        when(courses.isPublished(COURSE_ID)).thenReturn(true);
        when(enrollments.canAccess(LEARNER, COURSE_ID)).thenReturn(true);
        when(questions.findAllByAssessmentId(eq(ASSESSMENT_ID), any(PageRequest.class)))
                .thenReturn(new PageImpl<>(List.of(question), PageRequest.of(0, 20), 1));
        when(options.findAllByQuestionIdOrderByOrderAsc(question.getId())).thenReturn(List.of(correct, incorrect));

        var result = service.learnerQuestions(ASSESSMENT_ID, 0, 20);

        assertThat(result.content()).hasSize(1);
        assertThat(result.content().getFirst().options())
                .extracting(option -> option.text())
                .containsExactly("Java", "Python");
        // LearnerOptionResponse deliberately exposes only id, text and order; it has no correct-answer flag.
        verify(enrollments).canAccess(LEARNER, COURSE_ID);
    }

    @Test
    void cannotReadAnotherLearnersAttemptEvenWhenAttemptIdIsKnown() {
        when(learner.subject()).thenReturn(LEARNER);
        when(attempts.findByIdAndLearnerSubject("foreign-attempt", LEARNER)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getAttempt("foreign-attempt"))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));

        verify(attempts).findByIdAndLearnerSubject("foreign-attempt", LEARNER);
        verifyNoInteractions(answers, questions, options);
    }

    @Test
    void cannotStartAttemptForOfferingOutsideLearnersEnrollment() {
        String offeringId = "f4f4f4f4-1111-4111-8111-f4f4f4f4f4f4";
        when(learner.subject()).thenReturn(LEARNER);
        when(assessments.findByIdForUpdate(ASSESSMENT_ID)).thenReturn(Optional.of(publishedAssessment()));
        when(courses.isPublished(COURSE_ID)).thenReturn(true);
        when(enrollments.canAccess(LEARNER, COURSE_ID, offeringId)).thenReturn(false);

        assertThatThrownBy(() -> service.startAttempt(ASSESSMENT_ID, offeringId))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN));

        verify(attempts, never()).save(any());
        verify(attempts, never()).countByLearnerSubjectAndAssessmentId(anyString(), anyString());
    }

    private AssessmentEntity publishedAssessment() {
        var assessment = new AssessmentEntity(COURSE_ID, "Java Basics", null, 70, 2, NOW);
        assessment.publish(NOW);
        return assessment;
    }
}
