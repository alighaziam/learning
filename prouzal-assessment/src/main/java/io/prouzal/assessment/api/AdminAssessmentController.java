package io.prouzal.assessment.api;

import io.prouzal.assessment.api.dto.*;
import io.prouzal.assessment.application.AssessmentService;
import io.prouzal.assessment.domain.model.AssessmentStatus;
import io.prouzal.kernel.audit.AuditService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.beans.factory.annotation.Autowired;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin/assessments")
@PreAuthorize("hasRole('ADMIN')")
public class AdminAssessmentController {

    private static final Logger log = LoggerFactory.getLogger(AdminAssessmentController.class);
    private final AssessmentService service;
    private final AuditService audit;
    private final AdminAssessmentReadAuditRecorder readAudit;

    public AdminAssessmentController(AssessmentService service, AuditService audit) {
        this(service, audit, null);
    }

    @Autowired
    public AdminAssessmentController(AssessmentService service, AuditService audit,
                                     AdminAssessmentReadAuditRecorder readAudit) {
        this.service = service;
        this.audit = audit;
        this.readAudit = readAudit;
    }

    @GetMapping
    public AssessmentPageResponse search(@RequestParam(required = false) String q,
            @RequestParam(required = false) AssessmentStatus status,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "updatedAt") String sort,
            @RequestParam(defaultValue = "DESC") Sort.Direction direction,
            Authentication authentication) {
        AssessmentPageResponse result = service.search(q, status, page, size, sort, direction);
        recordRead(() -> readAudit.recordSearch(authentication.getName(), result.page(), result.size(),
                result.content().size()), authentication);
        return result;
    }

    @GetMapping("/{id}")
    public AssessmentResponse get(@PathVariable String id, Authentication authentication) {
        AssessmentResponse result = service.get(id);
        recordRead(() -> readAudit.recordAssessmentRead(authentication.getName(), id), authentication);
        return result;
    }

    private void recordRead(Runnable operation, Authentication authentication) {
        if (readAudit == null || authentication == null || authentication.getName() == null) return;
        try {
            operation.run();
        } catch (RuntimeException exception) {
            log.error("Unable to persist administrative assessment read audit event", exception);
        }
    }

    @PostMapping("/courses/{courseId}")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public AssessmentResponse create(@PathVariable String courseId, @Valid @RequestBody AssessmentRequest request,
                                     Authentication authentication) {
        AssessmentResponse created = service.create(courseId, request);
        audit.record(authentication.getName(), "ADMIN_ASSESSMENT_CREATE", "ASSESSMENT", created.id(),
                "SUCCESS", null, "Administrative assessment created");
        return created;
    }

    @PutMapping("/{id}")
    @Transactional
    public AssessmentResponse update(@PathVariable String id, @Valid @RequestBody AssessmentRequest request,
                                     Authentication authentication) {
        AssessmentResponse updated = service.update(id, request);
        audit.record(authentication.getName(), "ADMIN_ASSESSMENT_UPDATE", "ASSESSMENT", updated.id(),
                "SUCCESS", null, "Administrative assessment updated");
        return updated;
    }

    @PostMapping("/{id}/publish")
    @Transactional
    public AssessmentResponse publish(@PathVariable String id, Authentication authentication) {
        AssessmentResponse published = service.publish(id);
        audit.record(authentication.getName(), "ADMIN_ASSESSMENT_PUBLISH", "ASSESSMENT", published.id(),
                "SUCCESS", null, "Administrative assessment published");
        return published;
    }

    @PutMapping("/attempts/{attemptId}/grade")
    @Transactional
    public AttemptResponse gradeAttempt(@PathVariable String attemptId, @Valid @RequestBody GradeAttemptRequest request,
                                        Authentication authentication) {
        AttemptResponse graded = service.gradeAttempt(attemptId, request);
        audit.record(authentication.getName(), "ADMIN_ASSESSMENT_ATTEMPT_GRADE", "ASSESSMENT_ATTEMPT", attemptId,
                "SUCCESS", null, "Administrative assessment attempt graded");
        return graded;
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void archive(@PathVariable String id, Authentication authentication) {
        service.archive(id);
        audit.record(authentication.getName(), "ADMIN_ASSESSMENT_ARCHIVE", "ASSESSMENT", id,
                "SUCCESS", null, "Administrative assessment archived");
    }

    @GetMapping("/{id}/questions")
    public QuestionPageResponse questions(@PathVariable String id, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size, @RequestParam(defaultValue = "order") String sort,
            @RequestParam(defaultValue = "ASC") Sort.Direction direction, Authentication authentication) {
        QuestionPageResponse result = service.questions(id, page, size, sort, direction);
        recordRead(() -> readAudit.recordQuestionsRead(authentication.getName(), id,
                result.page(), result.size(), result.content().size()), authentication);
        return result;
    }

    @PostMapping("/{id}/questions")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public QuestionResponse createQuestion(@PathVariable String id, @Valid @RequestBody QuestionRequest request,
                                           Authentication authentication) {
        QuestionResponse created = service.createQuestion(id, request);
        audit.record(authentication.getName(), "ADMIN_ASSESSMENT_QUESTION_CREATE", "ASSESSMENT_QUESTION", created.id(),
                "SUCCESS", null, "Administrative assessment question created");
        return created;
    }

    @PutMapping("/{id}/questions/{questionId}")
    @Transactional
    public QuestionResponse updateQuestion(@PathVariable String id, @PathVariable String questionId,
            @Valid @RequestBody QuestionRequest request, Authentication authentication) {
        QuestionResponse updated = service.updateQuestion(id, questionId, request);
        audit.record(authentication.getName(), "ADMIN_ASSESSMENT_QUESTION_UPDATE", "ASSESSMENT_QUESTION", updated.id(),
                "SUCCESS", null, "Administrative assessment question updated");
        return updated;
    }

    @DeleteMapping("/{id}/questions/{questionId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void deleteQuestion(@PathVariable String id, @PathVariable String questionId, Authentication authentication) {
        service.deleteQuestion(id, questionId);
        audit.record(authentication.getName(), "ADMIN_ASSESSMENT_QUESTION_DELETE", "ASSESSMENT_QUESTION", questionId,
                "SUCCESS", null, "Administrative assessment question deleted");
    }
}
