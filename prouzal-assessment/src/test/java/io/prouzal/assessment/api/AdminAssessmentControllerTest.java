package io.prouzal.assessment.api;

import io.prouzal.assessment.api.dto.AssessmentPageResponse;
import io.prouzal.assessment.api.dto.AssessmentRequest;
import io.prouzal.assessment.api.dto.AssessmentResponse;
import io.prouzal.assessment.api.dto.QuestionPageResponse;
import io.prouzal.assessment.api.dto.QuestionRequest;
import io.prouzal.assessment.api.dto.QuestionResponse;
import io.prouzal.assessment.api.dto.OptionRequest;
import io.prouzal.assessment.application.AssessmentService;
import io.prouzal.assessment.domain.model.AssessmentStatus;
import io.prouzal.assessment.domain.model.QuestionType;
import io.prouzal.kernel.audit.AuditService;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class AdminAssessmentControllerTest {

    private final AssessmentService service = mock(AssessmentService.class);
    private final AuditService audit = mock(AuditService.class);
    private final Authentication administrator = mock(Authentication.class);
    private final AdminAssessmentController controller = new AdminAssessmentController(service, audit);
    private final AssessmentRequest assessmentRequest =
            new AssessmentRequest("Midterm", "Core concepts", 60, 2);
    private final QuestionRequest questionRequest = new QuestionRequest("Choose the answer",
            QuestionType.MULTIPLE_CHOICE, 5, 1,
            List.of(new OptionRequest("A", true, 1), new OptionRequest("B", false, 2)));

    @Test
    void searchesAssessmentsWithFiltersAndSorting() {
        var expected = new AssessmentPageResponse(List.of(), 1, 10, 11, 2);
        when(service.search("java", AssessmentStatus.PUBLISHED, 1, 10,
                "title", Sort.Direction.ASC)).thenReturn(expected);

        assertThat(controller.search("java", AssessmentStatus.PUBLISHED, 1, 10,
                "title", Sort.Direction.ASC, administrator)).isSameAs(expected);

        verify(service).search("java", AssessmentStatus.PUBLISHED, 1, 10,
                "title", Sort.Direction.ASC);
        verifyNoMoreInteractions(service);
    }

    @Test
    void getsAssessmentByIdentifier() {
        var expected = assessment("assessment-1");
        when(service.get("assessment-1")).thenReturn(expected);

        assertThat(controller.get("assessment-1", administrator)).isSameAs(expected);

        verify(service).get("assessment-1");
        verifyNoMoreInteractions(service);
    }

    @Test
    void auditsAssessmentSearchDetailAndQuestionReadsWithoutQuestionContent() {
        var readAudit = mock(AdminAssessmentReadAuditRecorder.class);
        when(administrator.getName()).thenReturn("admin-subject");
        var audited = new AdminAssessmentController(service, audit, readAudit);
        var searchPage = new AssessmentPageResponse(List.of(), 1, 10, 0, 0);
        var questionPage = new QuestionPageResponse(List.of(), 2, 15, 0, 0);
        when(service.search("private-search", AssessmentStatus.PUBLISHED, 1, 10,
                "title", Sort.Direction.ASC)).thenReturn(searchPage);
        when(service.get("assessment-1")).thenReturn(assessment("assessment-1"));
        when(service.questions("assessment-1", 2, 15, "points", Sort.Direction.DESC))
                .thenReturn(questionPage);

        audited.search("private-search", AssessmentStatus.PUBLISHED, 1, 10,
                "title", Sort.Direction.ASC, administrator);
        audited.get("assessment-1", administrator);
        audited.questions("assessment-1", 2, 15, "points", Sort.Direction.DESC, administrator);

        verify(readAudit).recordSearch("admin-subject", 1, 10, 0);
        verify(readAudit).recordAssessmentRead("admin-subject", "assessment-1");
        verify(readAudit).recordQuestionsRead("admin-subject", "assessment-1", 2, 15, 0);
    }

    @Test
    void createsAssessmentWithinCourse() {
        var expected = assessment("assessment-1");
        when(service.create("course-1", assessmentRequest)).thenReturn(expected);

        assertThat(controller.create("course-1", assessmentRequest, administrator)).isSameAs(expected);

        verify(service).create("course-1", assessmentRequest);
        verifyNoMoreInteractions(service);
    }

    @Test
    void updatesAssessmentByIdentifier() {
        var expected = assessment("assessment-1");
        when(service.update("assessment-1", assessmentRequest)).thenReturn(expected);

        assertThat(controller.update("assessment-1", assessmentRequest, administrator)).isSameAs(expected);

        verify(service).update("assessment-1", assessmentRequest);
        verifyNoMoreInteractions(service);
    }

    @Test
    void publishesAssessmentByIdentifier() {
        var expected = assessment("assessment-1");
        when(service.publish("assessment-1")).thenReturn(expected);

        assertThat(controller.publish("assessment-1", administrator)).isSameAs(expected);

        verify(service).publish("assessment-1");
        verifyNoMoreInteractions(service);
    }

    @Test
    void archivesAssessmentByIdentifier() {
        controller.archive("assessment-1", administrator);

        verify(service).archive("assessment-1");
        verifyNoMoreInteractions(service);
    }

    @Test
    void listsQuestionsWithRequestedPaginationAndSort() {
        var expected = new QuestionPageResponse(List.of(), 1, 10, 11, 2);
        when(service.questions("assessment-1", 1, 10, "points", Sort.Direction.DESC))
                .thenReturn(expected);

        assertThat(controller.questions("assessment-1", 1, 10, "points", Sort.Direction.DESC, administrator))
                .isSameAs(expected);

        verify(service).questions("assessment-1", 1, 10, "points", Sort.Direction.DESC);
        verifyNoMoreInteractions(service);
    }

    @Test
    void createsQuestionWithinAssessment() {
        var expected = question("question-1");
        when(service.createQuestion("assessment-1", questionRequest)).thenReturn(expected);

        assertThat(controller.createQuestion("assessment-1", questionRequest, administrator)).isSameAs(expected);

        verify(service).createQuestion("assessment-1", questionRequest);
        verifyNoMoreInteractions(service);
    }

    @Test
    void updatesQuestionWithinAssessment() {
        var expected = question("question-1");
        when(service.updateQuestion("assessment-1", "question-1", questionRequest)).thenReturn(expected);

        assertThat(controller.updateQuestion("assessment-1", "question-1", questionRequest, administrator))
                .isSameAs(expected);

        verify(service).updateQuestion("assessment-1", "question-1", questionRequest);
        verifyNoMoreInteractions(service);
    }

    @Test
    void deletesQuestionWithinAssessment() {
        controller.deleteQuestion("assessment-1", "question-1", administrator);

        verify(service).deleteQuestion("assessment-1", "question-1");
        verifyNoMoreInteractions(service);
    }

    @Test
    void requiresAdminRoleAtControllerBoundary() {
        assertThat(AdminAssessmentController.class.getAnnotation(PreAuthorize.class).value())
                .isEqualTo("hasRole('ADMIN')");
    }

    private AssessmentResponse assessment(String id) {
        var now = Instant.parse("2026-01-02T00:00:00Z");
        return new AssessmentResponse(id, "course-1", "Midterm", "Core concepts",
                60, 2, 0, AssessmentStatus.DRAFT, now, now, 0);
    }

    private QuestionResponse question(String id) {
        return new QuestionResponse(id, "assessment-1", "Choose the answer",
                QuestionType.MULTIPLE_CHOICE, 5, 1, List.of(), 0);
    }
}
