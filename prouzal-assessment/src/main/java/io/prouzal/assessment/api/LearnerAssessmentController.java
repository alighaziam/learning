package io.prouzal.assessment.api;
import io.prouzal.assessment.api.dto.*;
import io.prouzal.assessment.application.AssessmentService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
@RestController @RequestMapping("/api/v1/me/assessments") @PreAuthorize("hasRole('LEARNER')")
public class LearnerAssessmentController {
 private static final Logger log = LoggerFactory.getLogger(LearnerAssessmentController.class);
 private final AssessmentService service;
 private final LearnerAssessmentReadAuditRecorder readAudit;
 public LearnerAssessmentController(AssessmentService service){this(service,null);}
 @Autowired
 public LearnerAssessmentController(AssessmentService service,LearnerAssessmentReadAuditRecorder readAudit){this.service=service;this.readAudit=readAudit;}
 @GetMapping("/courses/{courseId}") public AssessmentPageResponse published(@PathVariable String courseId,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size){return service.publishedForCourse(courseId,page,size);}
 @GetMapping("/{id}/questions") public LearnerQuestionPageResponse questions(@PathVariable String id,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size){return service.learnerQuestions(id,page,size);}
 @PostMapping("/{id}/attempts") @ResponseStatus(HttpStatus.CREATED) public AttemptResponse start(@PathVariable String id,@RequestParam(required=false) String offeringId){return service.startAttempt(id,offeringId);}
 @PutMapping("/attempts/{attemptId}/questions/{questionId}/answer") public AttemptResponse answer(@PathVariable String attemptId,@PathVariable String questionId,@Valid @RequestBody AnswerRequest request){return service.answer(attemptId,questionId,request);}
 @PostMapping("/attempts/{attemptId}/submit") public AttemptResponse submit(@PathVariable String attemptId){return service.submit(attemptId);}
 @GetMapping("/attempts/{attemptId}/review") public AttemptReviewResponse review(@PathVariable String attemptId,Authentication authentication){
  AttemptReviewResponse result=service.learnerReviewAttempt(attemptId);
  recordRead(authentication,()->readAudit.recordAttemptRead(authentication.getName(),attemptId,"LEARNER_ASSESSMENT_ATTEMPT_REVIEWED"));
  return result;
 }
 @GetMapping("/attempts/{attemptId}") public AttemptResponse getAttempt(@PathVariable String attemptId,Authentication authentication){
  AttemptResponse result=service.getAttempt(attemptId);
  recordRead(authentication,()->readAudit.recordAttemptRead(authentication.getName(),attemptId,"LEARNER_ASSESSMENT_ATTEMPT_VIEWED"));
  return result;
 }
 @GetMapping("/attempts") public AttemptPageResponse myAttempts(@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size,@RequestParam(defaultValue="startedAt") String sort,@RequestParam(defaultValue="DESC") Sort.Direction direction,Authentication authentication){
  AttemptPageResponse result=service.myAttempts(page,size,sort,direction);
  recordRead(authentication,()->readAudit.recordAttemptsListRead(authentication.getName(),result.page(),result.size(),result.content().size()));
  return result;
 }
 private void recordRead(Authentication authentication,Runnable operation){
  if(readAudit==null||authentication==null||authentication.getName()==null)return;
  try{operation.run();}catch(RuntimeException exception){log.error("Unable to persist learner assessment read audit event",exception);}
 }
}
