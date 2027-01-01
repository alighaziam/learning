package io.prouzal.catalog.api;

import io.prouzal.catalog.api.dto.ChangeCourseStatusRequest;
import io.prouzal.catalog.api.dto.CoursePageResponse;
import io.prouzal.catalog.api.dto.CourseResponse;
import io.prouzal.catalog.api.dto.CreateCourseRequest;
import io.prouzal.catalog.api.dto.UpdateCourseRequest;
import io.prouzal.catalog.application.CourseCatalogService;
import io.prouzal.catalog.domain.model.CourseStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Validated
@PreAuthorize("hasRole('ADMIN')")
@RequestMapping("/api/v1/admin/catalog/courses")
public class AdminCourseCatalogController {

    private final CourseCatalogService service;

    public AdminCourseCatalogController(CourseCatalogService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'COURSES_READ', 'COURSES_WRITE')")
    public CoursePageResponse search(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) CourseStatus status,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(defaultValue = "createdAt") String sort,
            @RequestParam(defaultValue = "DESC") Sort.Direction direction) {
        return service.search(q, status, page, size, sort, direction);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'COURSES_READ', 'COURSES_WRITE')")
    public CourseResponse get(@PathVariable String id) {
        return service.get(id);
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'COURSES_WRITE')")
    @ResponseStatus(HttpStatus.CREATED)
    public CourseResponse create(@Valid @RequestBody CreateCourseRequest request, Authentication authentication) {
        return service.create(request.title(), request.slug(), request.summary(), authentication.getName());
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'COURSES_WRITE')")
    public CourseResponse update(@PathVariable String id, @Valid @RequestBody UpdateCourseRequest request,
                                 Authentication authentication) {
        return service.update(id, request.title(), request.slug(), request.summary(), authentication.getName());
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('ADMIN', 'COURSES_WRITE')")
    public CourseResponse changeStatus(@PathVariable String id,
                                       @Valid @RequestBody ChangeCourseStatusRequest request,
                                       Authentication authentication) {
        return service.changeStatus(id, request.status(), authentication.getName());
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'COURSES_WRITE')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void archive(@PathVariable String id, Authentication authentication) {
        service.archive(id, authentication.getName());
    }
}
