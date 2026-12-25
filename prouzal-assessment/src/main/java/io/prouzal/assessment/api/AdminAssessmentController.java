package io.prouzal.assessment.api;
import io.prouzal.assessment.api.dto.*;
import io.prouzal.assessment.application.AssessmentService;
import io.prouzal.assessment.domain.model.AssessmentStatus;
import jakarta.validation.Valid;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
@RestController @RequestMapping("/api/v1/admin/assessments") @PreAuthorize("hasRole('ADMIN')")
public class AdminAssessmentController {
 private final AssessmentService service; public AdminAssessmentController(AssessmentService service){this.service=service;}
 @GetMapping public AssessmentPageResponse search(@RequestParam(required=false) String q,@RequestParam(required=false) AssessmentStatus status,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size,@RequestParam(defaultValue="updatedAt") String sort,@RequestParam(defaultValue="DESC") Sort.Direction direction){return service.search(q,status,page,size,sort,direction);}
 @GetMapping("/{id}") public AssessmentResponse get(@PathVariable String id){return service.get(id);}
 @PostMapping("/courses/{courseId}") @ResponseStatus(HttpStatus.CREATED) public AssessmentResponse create(@PathVariable String courseId,@Valid @RequestBody AssessmentRequest request){return service.create(courseId,request);}
 @PutMapping("/{id}") public AssessmentResponse update(@PathVariable String id,@Valid @RequestBody AssessmentRequest request){return service.update(id,request);}
 @PostMapping("/{id}/publish") public AssessmentResponse publish(@PathVariable String id){return service.publish(id);}
 @PutMapping("/attempts/{attemptId}/grade") public AttemptResponse gradeAttempt(@PathVariable String attemptId,@Valid @RequestBody GradeAttemptRequest request){return service.gradeAttempt(attemptId,request);}
 @DeleteMapping("/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) public void archive(@PathVariable String id){service.archive(id);}
 @GetMapping("/{id}/questions") public QuestionPageResponse questions(@PathVariable String id,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size,@RequestParam(defaultValue="order") String sort,@RequestParam(defaultValue="ASC") Sort.Direction direction){return service.questions(id,page,size,sort,direction);}
 @PostMapping("/{id}/questions") @ResponseStatus(HttpStatus.CREATED) public QuestionResponse createQuestion(@PathVariable String id,@Valid @RequestBody QuestionRequest request){return service.createQuestion(id,request);}
 @PutMapping("/{id}/questions/{questionId}") public QuestionResponse updateQuestion(@PathVariable String id,@PathVariable String questionId,@Valid @RequestBody QuestionRequest request){return service.updateQuestion(id,questionId,request);}
 @DeleteMapping("/{id}/questions/{questionId}") @ResponseStatus(HttpStatus.NO_CONTENT) public void deleteQuestion(@PathVariable String id,@PathVariable String questionId){service.deleteQuestion(id,questionId);}
}
