package io.prouzal.learning.api;
import io.prouzal.learning.api.dto.*;
import io.prouzal.learning.application.LearningService;
import io.prouzal.learning.application.MathGamePracticeService;
import io.prouzal.learning.domain.model.EnrollmentStatus;
import jakarta.validation.Valid;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;
import java.util.List;
@RestController @RequestMapping("/api/v1/me/learning") @PreAuthorize("hasRole('LEARNER')")
public class LearningController {
 private final LearningService service; private final MathGamePracticeService games;
 public LearningController(LearningService service, MathGamePracticeService games){this.service=service;this.games=games;}
 @PostMapping("/enrollments") @ResponseStatus(HttpStatus.CREATED) public EnrollmentResponse enroll(@RequestParam String courseId,@RequestParam(required=false) String offeringId){return service.enroll(courseId,offeringId);}
 @GetMapping("/enrollments") public EnrollmentPageResponse search(@RequestParam(required=false) EnrollmentStatus status,@RequestParam(required=false) String q,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size,@RequestParam(defaultValue="updatedAt") String sort,@RequestParam(defaultValue="DESC") Sort.Direction direction){return service.search(status,q,page,size,sort,direction);}
 @GetMapping("/enrollments/{id}") public EnrollmentResponse get(@PathVariable String id){return service.get(id);}
 @PostMapping("/enrollments/{id}/cancel") public EnrollmentResponse cancel(@PathVariable String id){return service.cancel(id);}
 @PutMapping("/enrollments/{id}/progress") public LessonProgressResponse record(@PathVariable String id,@Valid @RequestBody RecordLessonProgressRequest request){return service.record(id,request);}
 @GetMapping("/enrollments/{id}/progress") public List<LessonProgressResponse> progress(@PathVariable String id){return service.progress(id);}
 @PostMapping("/games/math/sessions") @ResponseStatus(HttpStatus.CREATED) public MathGameSessionResponse recordMathGame(@Valid @RequestBody RecordMathGameSessionRequest request){return games.record(request);}
 @GetMapping("/games/math/sessions") public MathGameSessionPageResponse mathGameHistory(@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="10") int size){return games.history(page,size);}
}
