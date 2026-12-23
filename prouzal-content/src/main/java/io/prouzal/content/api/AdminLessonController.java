package io.prouzal.content.api;
import io.prouzal.content.api.dto.*;
import io.prouzal.content.application.LessonCatalogService;
import io.prouzal.content.domain.model.LessonStatus;
import jakarta.validation.Valid;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
@RestController @RequestMapping("/api/v1/admin/courses/{courseId}/lessons") @PreAuthorize("hasRole('ADMIN')")
public class AdminLessonController {
 private final LessonCatalogService service; public AdminLessonController(LessonCatalogService service){this.service=service;}
 @GetMapping public LessonPageResponse search(@PathVariable String courseId,@RequestParam(required=false) String q,@RequestParam(required=false) LessonStatus status,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size,@RequestParam(defaultValue="order") String sort,@RequestParam(defaultValue="ASC") Sort.Direction direction){return service.search(courseId,q,status,page,size,sort,direction);}
 @GetMapping("/{id}") public LessonResponse get(@PathVariable String courseId,@PathVariable String id){return service.get(courseId,id);}
 @PostMapping @ResponseStatus(HttpStatus.CREATED) public LessonResponse create(@PathVariable String courseId,@Valid @RequestBody LessonRequest request){return service.create(courseId,request);}
 @PutMapping("/{id}") public LessonResponse update(@PathVariable String courseId,@PathVariable String id,@Valid @RequestBody LessonRequest request){return service.update(courseId,id,request);}
 @PatchMapping("/{id}/status") public LessonResponse status(@PathVariable String courseId,@PathVariable String id,@RequestParam LessonStatus status){return service.changeStatus(courseId,id,status);}
 @DeleteMapping("/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) public void archive(@PathVariable String courseId,@PathVariable String id){service.archive(courseId,id);}
}