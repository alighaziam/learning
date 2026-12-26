package io.prouzal.assessment.api;
import io.prouzal.assessment.api.dto.*;
import io.prouzal.assessment.application.AssessmentService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
@RestController @RequestMapping("/api/v1/me/assessments") @PreAuthorize("hasRole('LEARNER')")
public class LearnerAssessmentController {
 private final AssessmentService service; public LearnerAssessmentController(AssessmentService service){this.service=service;}
 @GetMapping("/courses/{courseId}") public AssessmentPageResponse published(@PathVariable String courseId,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size){return service.publishedForCourse(courseId,page,size);}
 @GetMapping("/{id}/questions") public LearnerQuestionPageResponse questions(@PathVariable String id,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size){return service.learnerQuestions(id,page,size);}
 @PostMapping("/{id}/attempts") @ResponseStatus(HttpStatus.CREATED) public AttemptResponse start(@PathVariable String id,@RequestParam(required=false) String offeringId){return service.startAttempt(id,offeringId);}
 @PutMapping("/attempts/{attemptId}/questions/{questionId}/answer") public AttemptResponse answer(@PathVariable String attemptId,@PathVariable String questionId,@Valid @RequestBody AnswerRequest request){return service.answer(attemptId,questionId,request);}
 @PostMapping("/attempts/{attemptId}/submit") public AttemptResponse submit(@PathVariable String attemptId){return service.submit(attemptId);}
 @GetMapping("/attempts/{attemptId}/review") public AttemptReviewResponse review(@PathVariable String attemptId){return service.learnerReviewAttempt(attemptId);}
 @GetMapping("/attempts/{attemptId}") public AttemptResponse getAttempt(@PathVariable String attemptId){return service.getAttempt(attemptId);}
 @GetMapping("/attempts") public AttemptPageResponse myAttempts(@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size,@RequestParam(defaultValue="startedAt") String sort,@RequestParam(defaultValue="DESC") Sort.Direction direction){return service.myAttempts(page,size,sort,direction);}
}
