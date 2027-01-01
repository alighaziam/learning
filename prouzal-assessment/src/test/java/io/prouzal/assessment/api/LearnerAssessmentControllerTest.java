package io.prouzal.assessment.api;

import io.prouzal.assessment.api.dto.AnswerRequest;
import io.prouzal.assessment.api.dto.AssessmentPageResponse;
import io.prouzal.assessment.api.dto.AttemptPageResponse;
import io.prouzal.assessment.api.dto.AttemptResponse;
import io.prouzal.assessment.api.dto.LearnerQuestionPageResponse;
import io.prouzal.assessment.application.AssessmentService;
import io.prouzal.assessment.domain.model.AttemptStatus;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.Authentication;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class LearnerAssessmentControllerTest {

    private final AssessmentService service = mock(AssessmentService.class);
    private final LearnerAssessmentController controller = new LearnerAssessmentController(service);

    @Test
    void listsPublishedAssessmentsForCourse() {
        var expected = new AssessmentPageResponse(List.of(), 1, 10, 11, 2);
        when(service.publishedForCourse("course-1", 1, 10)).thenReturn(expected);

        assertThat(controller.published("course-1", 1, 10)).isSameAs(expected);

        verify(service).publishedForCourse("course-1", 1, 10);
        verifyNoMoreInteractions(service);
    }

    @Test
    void listsLearnerSafeQuestionsForAssessment() {
        var expected = new LearnerQuestionPageResponse(List.of(), 1, 10, 11, 2);
        when(service.learnerQuestions("assessment-1", 1, 10)).thenReturn(expected);

        assertThat(controller.questions("assessment-1", 1, 10)).isSameAs(expected);

        verify(service).learnerQuestions("assessment-1", 1, 10);
        verifyNoMoreInteractions(service);
    }

    @Test
    void startsAttemptWithOptionalOfferingScope() {
        var expected = attempt("attempt-1");
        when(service.startAttempt("assessment-1", "offering-1")).thenReturn(expected);

        assertThat(controller.start("assessment-1", "offering-1")).isSameAs(expected);

        verify(service).startAttempt("assessment-1", "offering-1");
        verifyNoMoreInteractions(service);
    }

    @Test
    void startsAttemptWithoutOfferingWhenNoneWasSelected() {
        var expected = attempt("attempt-1");
        when(service.startAttempt("assessment-1", null)).thenReturn(expected);

        assertThat(controller.start("assessment-1", null)).isSameAs(expected);

        verify(service).startAttempt("assessment-1", null);
        verifyNoMoreInteractions(service);
    }

    @Test
    void submitsAnswerForAttemptAndQuestion() {
        var request = new AnswerRequest(Set.of("option-1", "option-2"));
        var expected = attempt("attempt-1");
        when(service.answer("attempt-1", "question-1", request)).thenReturn(expected);

        assertThat(controller.answer("attempt-1", "question-1", request)).isSameAs(expected);

        verify(service).answer("attempt-1", "question-1", request);
        verifyNoMoreInteractions(service);
    }

    @Test
    void submitsAttempt() {
        var expected = attempt("attempt-1");
        when(service.submit("attempt-1")).thenReturn(expected);

        assertThat(controller.submit("attempt-1")).isSameAs(expected);

        verify(service).submit("attempt-1");
        verifyNoMoreInteractions(service);
    }

    @Test
    void getsAttemptByIdentifier() {
        var expected = attempt("attempt-1");
        when(service.getAttempt("attempt-1")).thenReturn(expected);

        assertThat(controller.getAttempt("attempt-1", mock(Authentication.class))).isSameAs(expected);

        verify(service).getAttempt("attempt-1");
        verifyNoMoreInteractions(service);
    }

    @Test
    void listsCurrentLearnerAttemptsWithSorting() {
        var expected = new AttemptPageResponse(List.of(), 1, 10, 11, 2);
        when(service.myAttempts(1, 10, "scorePercent", Sort.Direction.ASC)).thenReturn(expected);

        assertThat(controller.myAttempts(1, 10, "scorePercent", Sort.Direction.ASC, mock(Authentication.class))).isSameAs(expected);

        verify(service).myAttempts(1, 10, "scorePercent", Sort.Direction.ASC);
        verifyNoMoreInteractions(service);
    }

    @Test
    void auditsLearnerAttemptListAndSensitiveAttemptReviewReads() {
        var readAudit = mock(LearnerAssessmentReadAuditRecorder.class);
        var authentication = mock(Authentication.class);
        when(authentication.getName()).thenReturn("learner-subject");
        var audited = new LearnerAssessmentController(service, readAudit);
        var page = new AttemptPageResponse(List.of(), 2, 10, 0, 0);
        var attempt = attempt("attempt-1");
        var review = new io.prouzal.assessment.api.dto.AttemptReviewResponse("attempt-1","assessment-1",
                AttemptStatus.SUBMITTED,8,10,80,true,List.of());
        when(service.myAttempts(2, 10, "startedAt", Sort.Direction.DESC)).thenReturn(page);
        when(service.getAttempt("attempt-1")).thenReturn(attempt);
        when(service.learnerReviewAttempt("attempt-1")).thenReturn(review);

        audited.myAttempts(2, 10, "startedAt", Sort.Direction.DESC, authentication);
        audited.getAttempt("attempt-1", authentication);
        audited.review("attempt-1", authentication);

        verify(readAudit).recordAttemptsListRead("learner-subject", 2, 10, 0);
        verify(readAudit).recordAttemptRead("learner-subject", "attempt-1",
                "LEARNER_ASSESSMENT_ATTEMPT_VIEWED");
        verify(readAudit).recordAttemptRead("learner-subject", "attempt-1",
                "LEARNER_ASSESSMENT_ATTEMPT_REVIEWED");
    }

    private AttemptResponse attempt(String id) {
        return new AttemptResponse(id, "assessment-1", AttemptStatus.IN_PROGRESS,
                Instant.parse("2026-01-02T00:00:00Z"), null, null, false, 0, 10, 0, null, 0);
    }

    @Test
    void exposesManualGradingFeedbackOnlyThroughOwnedAttemptReview() {
        var expected=new io.prouzal.assessment.api.dto.AttemptReviewResponse("attempt-1","assessment-1",
                AttemptStatus.SUBMITTED,8,10,80,true,List.of(
                new io.prouzal.assessment.api.dto.EssayAnswerReview("question-1","Explain polymorphism",10,
                        "A common interface",8,"Good explanation")));
        when(service.learnerReviewAttempt("attempt-1")).thenReturn(expected);

        assertThat(controller.review("attempt-1", mock(Authentication.class))).isSameAs(expected);

        verify(service).learnerReviewAttempt("attempt-1");
        verifyNoMoreInteractions(service);
    }
}
