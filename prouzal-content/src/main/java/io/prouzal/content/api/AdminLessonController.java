package io.prouzal.content.api;

import io.prouzal.content.api.dto.*;
import io.prouzal.content.application.LessonCatalogService;
import io.prouzal.content.domain.model.LessonStatus;
import io.prouzal.kernel.audit.AuditService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin/courses/{courseId}/lessons")
@PreAuthorize("hasRole('ADMIN')")
public class AdminLessonController {

    private final LessonCatalogService service;
    private final AuditService audit;

    public AdminLessonController(LessonCatalogService service, AuditService audit) {
        this.service = service;
        this.audit = audit;
    }

    @GetMapping
    public LessonPageResponse search(@PathVariable String courseId,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) LessonStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "order") String sort,
            @RequestParam(defaultValue = "ASC") Sort.Direction direction) {
        return service.search(courseId, q, status, page, size, sort, direction);
    }

    @GetMapping("/{id}")
    public LessonResponse get(@PathVariable String courseId, @PathVariable String id) {
        return service.get(courseId, id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public LessonResponse create(@PathVariable String courseId, @Valid @RequestBody LessonRequest request,
                                 Authentication authentication) {
        LessonResponse created = service.create(courseId, request);
        audit.record(authentication.getName(), "LESSON_CREATED", "LESSON", created.id(),
                "SUCCESS", null, "status=" + created.status());
        return created;
    }

    @PutMapping("/{id}")
    @Transactional
    public LessonResponse update(@PathVariable String courseId, @PathVariable String id,
                                 @Valid @RequestBody LessonRequest request, Authentication authentication) {
        LessonResponse updated = service.update(courseId, id, request);
        audit.record(authentication.getName(), "LESSON_UPDATED", "LESSON", updated.id(),
                "SUCCESS", null, "status=" + updated.status());
        return updated;
    }

    @PatchMapping("/{id}/status")
    @Transactional
    public LessonResponse status(@PathVariable String courseId, @PathVariable String id,
                                 @RequestParam LessonStatus status, Authentication authentication) {
        LessonResponse changed = service.changeStatus(courseId, id, status);
        audit.record(authentication.getName(), "LESSON_STATUS_CHANGED", "LESSON", changed.id(),
                "SUCCESS", null, "to=" + changed.status());
        return changed;
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void archive(@PathVariable String courseId, @PathVariable String id, Authentication authentication) {
        service.archive(courseId, id);
        audit.record(authentication.getName(), "LESSON_ARCHIVED", "LESSON", id,
                "SUCCESS", null, "status=ARCHIVED");
    }
}
